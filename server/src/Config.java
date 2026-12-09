// Settings, set in main() before any other thread starts.
public class Config {
    public static int PORT = 5050;

    public static int ROWS = 4;
    public static int COLS = 6;
    public static int MIN_PLAYERS = 2;
    public static int MAX_PLAYERS = 4;

    public static int MATCH_SECONDS = 90;
    public static int SHOW_MS = 1000;
    public static int LOCK_MS = 1500;
    public static int HOLD_MS = 3000;
    public static int FREEZE_MS = 3000;
    public static int PEEK_MS = 1500;

    public static int TICK_MS = 100;
    public static int OUTBOX_SIZE = 256;
    public static int TIMEOUT_MS = 15000;

    // Experiment switches (off in the real game).
    public static boolean UNSAFE = false;
    public static int RACE_WINDOW_MS = 0;
    public static boolean DIRECT_WRITE = false;
    public static boolean QUIET = false;

    public static void log(String line) {
        if (!QUIET)
            System.out.println(line);
    }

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
