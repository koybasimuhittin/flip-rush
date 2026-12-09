# Flip Rush – Code Guide

This guide points to the parts of the code that matter for the demo and the presentation. There is no need to memorize everything: the concurrency core is about 150 lines.

## 1. The big picture

```
Phone (Kotlin)                            Java server
  UI  ──FLIP 7──▶  sender thread ──TCP──▶  ClientHandler thread (reads)
                                                │ room.flip(p, 7)
                                                ▼
                                           Room  (one monitor, synchronized)
                                                │ puts the event into every player's Outbox
                                                ▼
  UI ◀──REVEAL──  reader thread ◀──TCP──   ClientWriter thread (writes)
                                           RoomTicker thread (timers)
```

- The server is authoritative: the real game state lives only on the server. A phone only sends intentions (`FLIP 7`) and applies the events it receives.
- Server threads: `main` (accept), 2 per phone (`ClientHandler` reads, `ClientWriter` writes), 1 per room (`RoomTicker`).
- Only lecture tools are used: `Thread`, `synchronized`, `wait/notifyAll`. No `java.util.concurrent`.

## 2. The life of one card flip

1. A card is tapped on the phone: [Game.kt:64](android/app/src/main/java/edu/boun/cmpe436/memory/Game.kt#L64) queues the line `FLIP 7`. The sender thread writes it to the socket ([Connection.kt:35](android/app/src/main/java/edu/boun/cmpe436/memory/Connection.kt#L35)).
2. On the server, that phone's `ClientHandler` thread reads the line ([ClientHandler.java:59](server/src/ClientHandler.java#L59)) and calls `room.flip(...)`.
3. [Room.java:96](server/src/Room.java#L96) `flip`: **under one lock**, first the check (`checkFlip`, line 130), then the take (`takeCard`, line 148).
4. `takeCard` puts the event into every player's `Outbox` through `broadcast` (line 320). This never waits.
5. Each player's `ClientWriter` thread takes from its own Outbox and writes to the socket ([ClientWriter.java:18](server/src/ClientWriter.java#L18)).
6. The phone's reader thread gets the line, moves it to the UI thread ([Game.kt:94](android/app/src/main/java/edu/boun/cmpe436/memory/Game.kt#L94)) and `handle` turns the card face up (line 125).

## 3. Parts to know

| Code | What it does | Lecture link |
| --- | --- | --- |
| [Room.java:96](server/src/Room.java#L96) `flip` | Check + take in the same `synchronized` block. If two players tap the same card, the second finds it `HELD` and gets `REJECT`. | L2 critical section, L3 "atomic transaction" |
| [Room.java:114](server/src/Room.java#L114) `flipUnsafe` | Experiments only: check and take in two separate locks. Both players can get the card. | HW1-B Bug3 (NON_ATOMIC_TRANSACTION) |
| [Room.java:223](server/src/Room.java#L223) `tick` | Called by `RoomTicker` every 100 ms: flips a wrong pair back, flips a lone card back after 3 s, ends the match on time. | Monitor method, separate timer thread |
| [Room.java:274](server/src/Room.java#L274) `checkInvariants` | End-of-match check: no card collected twice, sum of scores = collected pairs. | Safety property |
| [Room.java:315](server/src/Room.java#L315) `nextSeq` | Order number for every event; the room is the single sequencer. TCP is FIFO per connection, so everyone sees the events in the same order. | L6 centralized, L10 total ordering |
| [Outbox.java:16](server/src/Outbox.java#L16) `put` | Puts into the bounded buffer. **Never waits**, because the caller holds the room lock. Full buffer = phone too slow, it is dropped. | L3 producer/consumer |
| [Outbox.java:38](server/src/Outbox.java#L38) `take` | `while (empty) wait()`: `while`, not `if`. | L3 Java-style monitor, HW1-B Bug1 |
| [Lobby.java:10](server/src/Lobby.java#L10), [Lobby.java:29](server/src/Lobby.java#L29) | List of rooms. The lock order is always Lobby → Room. | L4 deadlock prevention (no circular wait) |
| [ClientHandler.java:125](server/src/ClientHandler.java#L125) `leaveRoom` | First `room.leave` (the Room lock is taken and released), then `lobby.removeIfEmpty` (Lobby → Room). The reverse order never happens. | L4 lock ordering |
| [GameServer.java:28](server/src/GameServer.java#L28) `serve` | `ServerSocket.accept()` loop, one thread per connection. | L4-2 TCP sockets |

## 4. Why it is correct (short arguments)

**Only one player gets a card.** `checkFlip` and `takeCard` are in the same `synchronized (this)` block. Two `flip` calls cannot run at the same time; one runs after the other. The first finds the card `HIDDEN` and makes it `HELD`. The second finds it `HELD` and is rejected.

**A pair cannot be collected twice.** A card can only be collected while it is `HELD`, and then it becomes `COLLECTED`. A `COLLECTED` card never changes again (`checkFlip` only accepts `HIDDEN` cards).

**Scores add up.** Every collected pair adds exactly 1 point. STEAL moves a point from one player to another; the total stays the same. So at the end of a match, the sum of scores equals the number of collected pairs.

**No deadlock.** Locks are always taken in the same order: Lobby → Room → Outbox. Room never calls Lobby, Outbox never calls Room, so a circular wait cannot form. `Outbox.put` never waits, so the thread holding the room lock never waits for a phone.

**Everyone sees the same grid.** Events are produced under the room lock and put into every outbox in the same order. TCP keeps the order on each connection, and phones apply events in the order they arrive.

## 5. Android side (short)

| File | Job |
| --- | --- |
| [Connection.kt](android/app/src/main/java/edu/boun/cmpe436/memory/Connection.kt) | TCP: a sender thread (queue) and a reader thread. Android forbids network calls on the UI thread. |
| [Game.kt](android/app/src/main/java/edu/boun/cmpe436/memory/Game.kt) | Screen state and `handle`: applies server events in order and plays sounds. The phone decides nothing by itself. |
| [Ui.kt](android/app/src/main/java/edu/boun/cmpe436/memory/Ui.kt) | The 4 screens (Compose). Not related to concurrency. |
| [Sounds.kt](android/app/src/main/java/edu/boun/cmpe436/memory/Sounds.kt) | Music and effects. The sounds are generated by `tools/make_sounds.py`. |

## 6. Experiments (short)

- [Bot.java](bots/src/Bot.java): a fake phone. A monitor: the reader thread updates it, `flipAndWait` (line 155) waits for the answer.
- [Barrier.java](bots/src/Barrier.java): a monitor that lets the 4 bots of E2 tap at the same moment.
- [Experiments.java](bots/src/Experiments.java): E1 (line 118), E2 (186), E4 (243), E5 (310). E1–E4 run the server and the bots in one program on a free port. E5 uses the real `Room` and `Outbox` classes directly; one player's output goes into a 1 KB pipe that nobody reads.
- Run everything: `./experiments/run_all.sh` (about 5–10 minutes).

## 7. Possible questions in the demo

**Who wins when two players tap at the same time?**
The request that reaches the server first takes the lock first. A distributed system has no shared clock, so "who really tapped first" cannot be known (L5-2); arrival order at the server is the only fair measure.

**Why one lock per room? Wouldn't a lock per card be faster?**
One move changes several things: the card, the player's open cards, the score, and power-ups (FREEZE/STEAL affect another player). A lock per card means several locks, which means lock ordering and deadlock risk. One lock per room is simple and deadlock-free. Different rooms already run in parallel, and E4 shows the design is fast enough even with 400 bots.

**Why does `Outbox.put` never wait? In the lecture's bounded buffer the producer waits.**
Here the producer is the room. If it waited while holding the room lock, one slow phone would stop the whole room. So a full outbox is closed instead, and the heartbeat ([ClientHandler.java:61](server/src/ClientHandler.java#L61)) removes the phone after 15 s of silence. E5 measures exactly this.

**Why `while` and not `if`?**
In a Java monitor the state can change before a woken thread gets the lock back (Java-style monitor, L3). This was exactly HW1-B Bug1.

**Can it deadlock?**
No: one-way lock order (Lobby → Room → Outbox) and no waiting while holding a lock. The circular-wait condition cannot hold (L4).

**What is `--unsafe`?**
Experiments only. Check and take are in two separate `synchronized` blocks. E2/E3 show that then several players can get the same card.

**Why doesn't the phone open the card by itself?**
To keep the server authoritative. Symbols of face-down cards are never sent to phones (except for PEEK), so nobody can cheat and everyone sees the same state.
