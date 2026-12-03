# Flip Rush – Demo Script

About 4–5 minutes, during the "Live demo" slide.

## Before the presentation (checklist)

- [ ] Phone hotspot on; laptop connected to it.
- [ ] `cd server && ./run.sh` starts and prints an IP such as `172.20.10.x` (iPhone) or `192.168.x.x` (Android). Write it on the demo slide.
- [ ] macOS firewall allows incoming connections for `java` (System Settings → Network → Firewall → Options).
- [ ] Latest APK installed on 2–3 phones (`android/app/build/outputs/apk/release/app-release.apk`).
- [ ] Each phone: name entered, server address = the laptop IP, music off (effects on).
- [ ] One rehearsal match on the hotspot the same day.
- [ ] Terminal with the server log visible next to the slides.

## Script

1. **Start the server (20 s).** Show the terminal: `./run.sh` and the printed IP. Say: "One Java process, one thread per phone for reading, one for writing, one per room for timers."
2. **Create and join (40 s).** Phone A taps "Create a room"; the room code appears. Phones B and C join with the code. The lobby shows all players in their colors. Phone A taps "Start match".
3. **Flip in parallel (60 s).** Everyone plays normally for a few seconds. Point out: a card opened on one phone appears on all phones, framed in the opener's color; a wrong pair stays visible for a second and the player is locked.
4. **Same card, same moment (40 s).** Count down "3, 2, 1, tap" and let everyone tap the same face-down card. One phone gets it; the others show "Too late, someone else has that card". Say: "The server decided by arrival order under the room lock; there is no global clock."
5. **Power-ups (40 s).** If someone matches FREEZE or STEAL, show the effect on the leading player's phone. (If none appear naturally, describe them with the slide.)
6. **End of match (30 s).** Let the timer run out or all pairs be found. Show the result screen and the server log line:
   `MATCH_END room=… pairs=12 scoreSum=12 doubleCollected=0 ok=true`

## If something goes wrong

| Problem | Fix |
| --- | --- |
| "Cannot reach server" | Check that the phone is on the hotspot and the IP matches the one `run.sh` printed; check the firewall. |
| IP changed | Restart `./run.sh`, read the new IP, update it on the phones. |
| A phone drops out | It can rejoin from the home screen with the room code while the room is in the lobby. |
| No network at all | Run the game with `nc` in two terminals (`HELLO a`, `CREATE`, `START`, `FLIP 3`) or show the E2 chart. |
