// All game settings in one place. They are set once in main() before any
// other thread starts, so every thread sees the final values.
public class Config {
    public static int PORT = 5050;

    public static int ROWS = 4;
    public static int COLS = 6;
    public static int MIN_PLAYERS = 2;
    public static int MAX_PLAYERS = 4;

    public static int MATCH_SECONDS = 90;
    public static int SHOW_MS = 1000;   // a wrong pair stays visible this long
    public static int LOCK_MS = 1500;   // lockout after a wrong guess
    public static int HOLD_MS = 3000;   // a single open card flips back after this
    public static int FREEZE_MS = 3000; // FREEZE power-up
    public static int PEEK_MS = 1500;   // PEEK power-up

    public static int TICK_MS = 100;      // how often a room checks its timers
    public static int OUTBOX_SIZE = 256;  // messages waiting for one slow phone

    // Experiment switches (off in the real game).
    public static boolean UNSAFE = false;  // flip check and flip action in two separate locks
    public static int RACE_WINDOW_MS = 0;  // extra delay between them in UNSAFE mode
    public static boolean DIRECT_WRITE = false; // write to sockets while holding the room lock
    public static int SOCKET_SEND_BUFFER = 0;    // > 0: small TCP send buffer (experiment E5)
    public static boolean QUIET = false;         // no log lines (experiments with many bots)

    public static void log(String line) {
        if (!QUIET)
            System.out.println(line);
    }

    // Reads options like: --port 5050 --match-seconds 60 --unsafe
    public static void parse(String[] args) {
        for (int i = 0; i < args.length; i++) {
            String a = args[i];
            if (a.equals("--unsafe")) UNSAFE = true;
            else if (a.equals("--direct-write")) DIRECT_WRITE = true;
            else if (i + 1 < args.length) {
                int v = Integer.parseInt(args[++i]);
                if (a.equals("--port")) PORT = v;
                else if (a.equals("--min-players")) MIN_PLAYERS = v;
                else if (a.equals("--match-seconds")) MATCH_SECONDS = v;
                else if (a.equals("--show-ms")) SHOW_MS = v;
                else if (a.equals("--lock-ms")) LOCK_MS = v;
                else if (a.equals("--hold-ms")) HOLD_MS = v;
                else if (a.equals("--race-window-ms")) RACE_WINDOW_MS = v;
                else System.err.println("unknown option " + a);
            } else {
                System.err.println("unknown option " + a);
            }
        }
    }
}
