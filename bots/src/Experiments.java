import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.io.PrintWriter;
import java.net.ServerSocket;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Random;

// Runs the experiments of PLAN.md section 7. The game server runs inside this
// same program (on a free port) and the players are Bot objects.
//
//   java -cp out Experiments e1 safe|unsafe0|unsafe1   correctness under load (E1, E3)
//   java -cp out Experiments e2 safe|unsafe0|unsafe2   same card at the same time (E2, E3)
//   java -cp out Experiments e4                        latency vs number of rooms
//   java -cp out Experiments e5 outbox|direct          one slow phone in the room
//
// Every run appends rows to a CSV file in the folder given by --out (default: .).
public class Experiments {
    static String outDir = ".";
    static int port;

    public static void main(String[] args) throws Exception {
        if (args.length >= 4 && args[args.length - 2].equals("--out"))
            outDir = args[args.length - 1];
        String exp = args[0];
        String mode = args.length > 1 && !args[1].startsWith("--") ? args[1] : "";
        switch (exp) {
            case "e1": e1(mode); break;
            case "e2": e2(mode); break;
            case "e4": e4(); break;
            case "e5": e5(mode); break;
            default: System.err.println("unknown experiment " + exp);
        }
        System.exit(0); // server threads are still running
    }

    // ------------------------------------------------------------ helpers

    static void startServer() throws IOException {
        Config.QUIET = true;
        Config.MIN_PLAYERS = 1;
        ServerSocket server = new ServerSocket(0);
        port = server.getLocalPort();
        Thread t = new Thread(() -> {
            try {
                GameServer.serve(new Lobby(), server);
            } catch (IOException e) {
            }
        });
        t.setDaemon(true);
        t.start();
    }

    // Applies an unsafe mode like "unsafe2" (race window 2 ms). Returns the window.
    static int applyMode(String mode) {
        if (mode.startsWith("unsafe")) {
            Config.UNSAFE = true;
            Config.RACE_WINDOW_MS = Integer.parseInt(mode.substring(6));
            return Config.RACE_WINDOW_MS;
        }
        return 0;
    }

    // One room: bots[0] creates it (host), the others join with the code.
    static Bot[] makeRoom(int normal, long seed) throws IOException {
        Bot[] bots = new Bot[normal];
        for (int i = 0; i < normal; i++) {
            bots[i] = new Bot("127.0.0.1", port, seed + i);
            bots[i].send("HELLO bot" + i);
            if (i == 0) {
                bots[0].send("CREATE");
                if (!bots[0].awaitRoom(5000))
                    throw new IOException("room was not created");
            } else {
                bots[i].send("JOIN " + bots[0].getRoomCode());
                if (!bots[i].awaitRoom(5000))
                    throw new IOException("could not join");
            }
        }
        return bots;
    }

    static void closeAll(List<Bot> bots) {
        for (Bot b : bots) {
            b.send("LEAVE");
            b.close();
        }
        BotUtil.sleep(300); // let the server clean up the rooms
    }

    static void joinAll(List<Thread> threads) {
        for (Thread t : threads) {
            try {
                t.join();
            } catch (InterruptedException e) {
            }
        }
    }

    static PrintWriter csv(String name, String header) throws IOException {
        File f = new File(outDir, name);
        boolean fresh = !f.exists();
        PrintWriter w = new PrintWriter(new FileWriter(f, true));
        if (fresh)
            w.println(header);
        return w;
    }

    static double ms(long ns) {
        return ns / 1_000_000.0;
    }

    // value at percentile p (0..100) of a sorted list
    static long percentile(List<Long> sorted, double p) {
        if (sorted.isEmpty())
            return 0;
        int i = (int) Math.ceil(p / 100.0 * sorted.size()) - 1;
        return sorted.get(Math.max(0, Math.min(sorted.size() - 1, i)));
    }

    // ----------------------------------------------------------------- E1

    // Rooms of 4 bots play full matches as fast as they can. Afterwards we
    // check: no card collected twice, and all 4 phones of a room ended with
    // the same picture of the grid.
    static void e1(String mode) throws Exception {
        int window = applyMode(mode);
        Config.MATCH_SECONDS = 40;
        Config.SHOW_MS = 150;
        Config.LOCK_MS = 200;
        Config.HOLD_MS = 1000;
        startServer();
        PrintWriter w = csv("e1_correctness.csv",
                "mode,race_window_ms,rooms,run,matches,pairs_collected,double_collected,view_mismatch,flips,taken_rejects,seconds");
        int[] roomCounts = { 1, 10, 50 };
        for (int rooms : roomCounts) {
            for (int run = 1; run <= 10; run++) {
                Stats.reset();
                long t0 = System.currentTimeMillis();
                List<Bot[]> all = new ArrayList<>();
                List<Bot> flat = new ArrayList<>();
                for (int r = 0; r < rooms; r++) {
                    Bot[] room = makeRoom(4, run * 1000L + r * 10);
                    all.add(room);
                    flat.addAll(Arrays.asList(room));
                }
                for (Bot[] room : all)
                    room[0].send("START");
                List<Thread> actors = new ArrayList<>();
                long deadline = System.currentTimeMillis() + 45_000;
                for (Bot b : flat) {
                    Thread t = new Thread(() -> {
                        if (b.awaitStarted(1, 5000))
                            b.playMatch(20, deadline);
                        b.awaitEnded(1, 5000);
                    });
                    actors.add(t);
                    t.start();
                }
                joinAll(actors);
                double seconds = (System.currentTimeMillis() - t0) / 1000.0;

                int viewMismatch = 0, flips = 0, taken = 0;
                for (Bot[] room : all) {
                    int[] first = room[0].collectedView();
                    for (Bot b : room)
                        if (!Arrays.equals(first, b.collectedView()))
                            viewMismatch++;
                }
                for (Bot b : flat) {
                    flips += b.getFlips();
                    taken += b.getRejects("TAKEN");
                }
                closeAll(flat);
                int[] s = Stats.snapshot(); // matches, pairs, doubleCollected, badScoreSums
                w.printf("%s,%d,%d,%d,%d,%d,%d,%d,%d,%d,%.2f%n", mode.replaceAll("\\d", ""), window, rooms, run,
                        s[0], s[1], s[2], viewMismatch, flips, taken, seconds);
                w.flush();
                System.out.printf("E1 %s rooms=%d run=%d matches=%d pairs=%d doubles=%d viewMismatch=%d %.1fs%n",
                        mode, rooms, run, s[0], s[1], s[2], viewMismatch, seconds);
            }
        }
        w.close();
    }

    // ----------------------------------------------------------------- E2

    // 4 bots, 1000 rounds. Each round is a fresh match in which all 4 bots
    // tap the SAME card at the same moment (a barrier releases them together).
    // Exactly one of them should get the card.
    static void e2(String mode) throws Exception {
        int window = applyMode(mode);
        Config.MATCH_SECONDS = 60;
        startServer();
        final int rounds = 1000;
        Bot[] bots = makeRoom(4, 42);
        Random random = new Random(7);
        int[] card = new int[rounds + 1];
        for (int r = 1; r <= rounds; r++)
            card[r] = random.nextInt(Bot.CARDS);
        boolean[][] won = new boolean[rounds + 1][4];
        Barrier tapTogether = new Barrier(4);
        Barrier roundDone = new Barrier(4);

        List<Thread> actors = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            final int me = i;
            Thread t = new Thread(() -> {
                Bot b = bots[me];
                for (int r = 1; r <= rounds; r++) {
                    if (me == 0)
                        b.send("START");
                    b.awaitStarted(r, 5000);
                    tapTogether.await();
                    won[r][me] = b.flipAndWait(card[r], 3000).equals("WIN");
                    roundDone.await();
                    if (me == 0)
                        b.send("STOP");
                    b.awaitEnded(r, 5000);
                }
            });
            actors.add(t);
            t.start();
        }
        joinAll(actors); // join(): the won[][] writes are visible after this

        int one = 0, multi = 0, none = 0, maxWinners = 0;
        for (int r = 1; r <= rounds; r++) {
            int winners = 0;
            for (int i = 0; i < 4; i++)
                if (won[r][i])
                    winners++;
            if (winners == 1) one++;
            else if (winners == 0) none++;
            else multi++;
            maxWinners = Math.max(maxWinners, winners);
        }
        closeAll(Arrays.asList(bots));
        PrintWriter w = csv("e2_contention.csv",
                "mode,race_window_ms,rounds,one_winner,multi_winner,no_winner,max_winners");
        w.printf("%s,%d,%d,%d,%d,%d,%d%n", mode.replaceAll("\\d", ""), window, rounds, one, multi, none, maxWinners);
        w.close();
        System.out.printf("E2 %s rounds=%d oneWinner=%d multiWinner=%d noWinner=%d max=%d%n",
                mode, rounds, one, multi, none, maxWinners);
    }

    // ----------------------------------------------------------------- E4

    // More and more rooms of 4 bots play for 15 s (new match whenever one
    // ends). We measure the time from sending FLIP to getting the answer.
    static void e4() throws Exception {
        Config.MATCH_SECONDS = 600;
        Config.SHOW_MS = 300;
        Config.LOCK_MS = 400;
        Config.HOLD_MS = 1500;
        startServer();
        PrintWriter w = csv("e4_latency.csv",
                "rooms,clients,flips,flips_per_sec,mean_ms,p50_ms,p95_ms,p99_ms,max_ms,timeouts");
        int[] roomCounts = { 1, 10, 50, 100 };
        for (int rooms : roomCounts) {
            List<Bot[]> all = new ArrayList<>();
            List<Bot> flat = new ArrayList<>();
            for (int r = 0; r < rooms; r++) {
                Bot[] room = makeRoom(4, 5000L + r * 10);
                all.add(room);
                flat.addAll(Arrays.asList(room));
            }
            final int seconds = 15;
            long deadline = System.currentTimeMillis() + seconds * 1000L;
            List<Thread> actors = new ArrayList<>();
            for (Bot[] room : all) {
                for (int i = 0; i < 4; i++) {
                    final Bot b = room[i];
                    final boolean host = i == 0;
                    Thread t = new Thread(() -> playRepeatedly(b, host, 50, deadline));
                    actors.add(t);
                    t.start();
                }
            }
            joinAll(actors);
            List<Long> lat = new ArrayList<>();
            int flips = 0, timeouts = 0;
            for (Bot b : flat) {
                lat.addAll(b.getLatencies());
                flips += b.getFlips();
                timeouts += b.getTimeouts();
            }
            closeAll(flat);
            Collections.sort(lat);
            double mean = lat.stream().mapToLong(Long::longValue).average().orElse(0);
            w.printf("%d,%d,%d,%.1f,%.3f,%.3f,%.3f,%.3f,%.3f,%d%n", rooms, rooms * 4, flips, flips / (double) seconds,
                    ms((long) mean), ms(percentile(lat, 50)), ms(percentile(lat, 95)), ms(percentile(lat, 99)),
                    ms(percentile(lat, 100)), timeouts);
            w.flush();
            System.out.printf("E4 rooms=%d flips=%d p50=%.2fms p95=%.2fms max=%.2fms%n", rooms, flips,
                    ms(percentile(lat, 50)), ms(percentile(lat, 95)), ms(percentile(lat, 100)));
        }
        w.close();
    }

    // Plays match after match until the deadline. The host starts each match.
    static void playRepeatedly(Bot b, boolean host, int thinkMaxMs, long deadline) {
        int m = 1;
        while (System.currentTimeMillis() < deadline) {
            if (host)
                b.send("START");
            if (!b.awaitStarted(m, 3000))
                break;
            b.playMatch(thinkMaxMs, deadline);
            if (System.currentTimeMillis() >= deadline || !b.awaitEnded(m, 3000))
                break;
            m++;
        }
    }

    // ----------------------------------------------------------------- E5

    // 3 normal bots + 1 phone that reads very slowly (one line per 100 ms).
    // With the Outbox design the room keeps going and the slow phone is dropped.
    // With DIRECT_WRITE the room writes to the slow socket while holding its
    // lock, so everyone in the room has to wait for the slow phone.
    static void e5(String mode) throws Exception {
        Config.DIRECT_WRITE = mode.equals("direct");
        Config.SOCKET_SEND_BUFFER = 4096; // small buffers so the effect shows within seconds
        Config.MATCH_SECONDS = 600;
        Config.SHOW_MS = 300;
        Config.LOCK_MS = 400;
        Config.HOLD_MS = 1500;
        startServer();
        Bot[] normal = makeRoom(3, 900);
        Bot slow = new Bot("127.0.0.1", port, 999, 2048, 100);
        slow.send("HELLO slow");
        slow.send("JOIN " + normal[0].getRoomCode());
        slow.awaitRoom(5000);

        final int seconds = 15;
        long deadline = System.currentTimeMillis() + seconds * 1000L;
        List<Thread> actors = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            final Bot b = normal[i];
            final boolean host = i == 0;
            Thread t = new Thread(() -> playRepeatedly(b, host, 20, deadline));
            actors.add(t);
            t.start();
        }
        joinAll(actors);
        boolean slowDropped = slow.isClosed();
        List<Long> lat = new ArrayList<>();
        int flips = 0, timeouts = 0;
        for (Bot b : normal) {
            lat.addAll(b.getLatencies());
            flips += b.getFlips();
            timeouts += b.getTimeouts();
        }
        slow.close();
        closeAll(Arrays.asList(normal));
        Collections.sort(lat);
        double mean = lat.stream().mapToLong(Long::longValue).average().orElse(0);
        PrintWriter w = csv("e5_slow_client.csv",
                "mode,flips,flips_per_sec,mean_ms,p95_ms,max_ms,timeouts,slow_client_dropped");
        w.printf("%s,%d,%.1f,%.3f,%.3f,%.3f,%d,%b%n", mode, flips, flips / (double) seconds, ms((long) mean),
                ms(percentile(lat, 95)), ms(percentile(lat, 100)), timeouts, slowDropped);
        w.close();
        System.out.printf("E5 %s flips=%d mean=%.2fms p95=%.2fms timeouts=%d slowDropped=%b%n", mode, flips,
                ms((long) mean), ms(percentile(lat, 95)), timeouts, slowDropped);
    }
}
