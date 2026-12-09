# Flip Rush – Demo Script

About 4–5 minutes, during the "Live demo" slide.

## Before the presentation (checklist)

- [ ] The cloud server answers: `nc -vz 34.185.154.215 5050` says "succeeded". Try it on the classroom Wi-Fi too.
- [ ] `server/cloud/logs.sh` shows the live log.
- [ ] Latest APK installed on 2–3 phones (`android/app/build/outputs/apk/release/app-release.apk`).
- [ ] Each phone: name entered, server address = `34.185.154.215` (the default since version 1.1), music off (effects on).
- [ ] Do not lock the phones or switch apps during a match: Android closes the connection after a few seconds.
- [ ] One rehearsal match in the classroom the same day.
- [ ] Terminal with the server log visible next to the slides.

## Script

1. **Show the server (20 s).** Show the terminal with `server/cloud/logs.sh`. Say: "The server runs in the cloud: one Java process, one thread per phone for reading, one for writing, one per room for timers."
2. **Create and join (40 s).** Phone A taps "Create a room"; the room code appears. Phones B and C join with the code. The lobby shows all players in their colors. Phone A taps "Start match".
3. **Flip in parallel (60 s).** Everyone plays normally for a few seconds. Point out: a card opened on one phone appears on all phones, framed in the opener's color; a wrong pair stays visible for a second and the player is locked.
4. **Same card, same moment (40 s).** Count down "3, 2, 1, tap" and let everyone tap the same face-down card. One phone gets it; the others show "Too late, someone else has that card". Say: "The server decided by arrival order under the room lock; there is no global clock."
5. **Power-ups (40 s).** If someone matches FREEZE or STEAL, show the effect on the leading player's phone. (If none appear naturally, describe them with the slide.)
6. **End of match (30 s).** Let the timer run out or all pairs be found. Show the result screen and the server log line:
   `MATCH_END room=… pairs=12 scoreSum=12 doubleCollected=0 ok=true`

## If something goes wrong

| Problem | Fix |
| --- | --- |
| "Cannot reach server" | Switch the phone to mobile data (the Wi-Fi may block port 5050) and check the server address. |
| Cloud server down | Backup: phone hotspot on, laptop joins it, `cd server && ./run.sh`, type the printed IP as the server address. If it is blocked, allow `java` in the macOS firewall. |
| A phone drops out | It can rejoin from the home screen with the room code while the room is in the lobby. |
| No network at all | Run the game with `nc` in two terminals (`HELLO a`, `CREATE`, `START`, `FLIP 3`) or show the Experiment 1 chart. |
