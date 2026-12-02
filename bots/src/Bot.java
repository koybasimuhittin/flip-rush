import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Random;

// Fake phone for the experiments. A monitor: the reader thread updates it, the driver waits on it.
public class Bot {
    static final int CARDS = 24;

    private final Socket socket;
    private final PrintWriter out;
    private final Random random;

    private int myId = 0;
    private String roomCode = null;
    private int matchesStarted = 0;
    private int matchesEnded = 0;
    private boolean playing = false;
    private boolean closed = false;

    private final String[] known = new String[CARDS];
    private final int[] holder = new int[CARDS];
    private final int[] collectedBy = new int[CARDS];
    private final ArrayList<Integer> mine = new ArrayList<>();

    private int waitingCard = -1;
    private String outcome = null;
    private long sentAt = 0;

    final ArrayList<Long> latenciesNs = new ArrayList<>();
    private int flips = 0;
    private int timeouts = 0;
    private final HashMap<String, Integer> rejects = new HashMap<>();

    public Bot(String host, int port, long seed) throws IOException {
        this.random = new Random(seed);
        socket = new Socket();
        socket.connect(new InetSocketAddress(host, port), 5000);
        socket.setTcpNoDelay(true);
        out = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8));
        Thread reader = new Thread(this::readLoop);
        reader.setDaemon(true);
        reader.start();
    }

    public void send(String line) {
        synchronized (out) {
            out.print(line);
            out.print('\n');
            out.flush();
        }
    }

    private void readLoop() {
        try {
            BufferedReader in = new BufferedReader(
                    new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
            String line;
            while (true) {
                line = in.readLine();
                if (line == null)
                    break;
                handle(line.split(" "));
            }
        } catch (IOException e) {
        }
        synchronized (this) {
            closed = true;
            notifyAll();
        }
    }

    public void close() {
        try {
            socket.close();
        } catch (IOException e) {
        }
    }

    private synchronized void handle(String[] w) {
        switch (w[0]) {
            case "WELCOME":
                myId = Integer.parseInt(w[1]);
                break;
            case "ROOM":
                roomCode = w[1];
                break;
            case "STARTED":
                for (int i = 0; i < CARDS; i++) {
                    known[i] = null;
                    holder[i] = 0;
                    collectedBy[i] = 0;
                }
                mine.clear();
                playing = true;
                matchesStarted++;
                break;
            case "REVEAL": {
                int card = Integer.parseInt(w[2]);
                int who = Integer.parseInt(w[4]);
                known[card] = w[3];
                holder[card] = who;
                if (who == myId) {
                    mine.add(card);
                    if (card == waitingCard && outcome == null)
                        finish("WIN");
                }
                break;
            }
            case "HIDE":
                for (int k = 2; k < w.length; k++) {
                    int card = Integer.parseInt(w[k]);
                    holder[card] = 0;
                    mine.remove(Integer.valueOf(card));
                }
                break;
            case "MATCH": {
                int who = Integer.parseInt(w[4]);
                for (int k = 2; k <= 3; k++) {
                    int card = Integer.parseInt(w[k]);
                    collectedBy[card] = who;
                    holder[card] = 0;
                    mine.remove(Integer.valueOf(card));
                }
                break;
            }
            case "REJECT": {
                int card = Integer.parseInt(w[1]);
                rejects.merge(w[2], 1, Integer::sum);
                if (card == waitingCard && outcome == null)
                    finish(w[2]);
                break;
            }
            case "END":
                playing = false;
                matchesEnded++;
                break;
        }
        notifyAll();
    }

    private void finish(String result) {
        outcome = result;
        latenciesNs.add(System.nanoTime() - sentAt);
    }

    // Sends FLIP and waits for this bot's REVEAL or a REJECT (records the latency).
    public synchronized String flipAndWait(int card, long timeoutMs) {
        waitingCard = card;
        outcome = null;
        sentAt = System.nanoTime();
        flips++;
        send("FLIP " + card);
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (outcome == null && !closed) {
            long left = deadline - System.currentTimeMillis();
            if (left <= 0) {
                timeouts++;
                waitingCard = -1;
                return "TIMEOUT";
            }
            BotUtil.waitMs(this, left);
        }
        waitingCard = -1;
        return outcome == null ? "CLOSED" : outcome;
    }

    // Perfect-memory player: finish a pair, else try a known pair, else a random hidden card.
    public synchronized int chooseCard() {
        if (mine.size() >= 2)
            return -1;
        if (mine.size() == 1) {
            String s = known[mine.get(0)];
            for (int i = 0; i < CARDS; i++)
                if (i != mine.get(0) && hidden(i) && s.equals(known[i]))
                    return i;
        } else {
            for (int i = 0; i < CARDS; i++)
                for (int j = i + 1; j < CARDS; j++)
                    if (hidden(i) && hidden(j) && known[i] != null && known[i].equals(known[j]))
                        return i;
        }
        ArrayList<Integer> unknown = new ArrayList<>();
        ArrayList<Integer> any = new ArrayList<>();
        for (int i = 0; i < CARDS; i++) {
            if (hidden(i)) {
                any.add(i);
                if (known[i] == null)
                    unknown.add(i);
            }
        }
        if (!unknown.isEmpty())
            return unknown.get(random.nextInt(unknown.size()));
        if (!any.isEmpty())
            return any.get(random.nextInt(any.size()));
        return -1;
    }

    private boolean hidden(int i) {
        return holder[i] == 0 && collectedBy[i] == 0;
    }

    public void playMatch(int thinkMaxMs, long deadlineMs) {
        while (isPlaying() && System.currentTimeMillis() < deadlineMs) {
            int card = chooseCard();
            if (card < 0) {
                BotUtil.sleep(10);
                continue;
            }
            String r = flipAndWait(card, 3000);
            if (r.equals("LOCKED") || r.equals("FROZEN") || r.equals("BUSY"))
                BotUtil.sleep(20);
            if (thinkMaxMs > 0)
                BotUtil.sleep(random.nextInt(thinkMaxMs + 1));
        }
    }

    public synchronized boolean awaitRoom(long timeoutMs) {
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (roomCode == null && !closed && System.currentTimeMillis() < deadline)
            BotUtil.waitMs(this, deadline - System.currentTimeMillis());
        return roomCode != null;
    }

    public synchronized boolean awaitStarted(int n, long timeoutMs) {
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (matchesStarted < n && !closed && System.currentTimeMillis() < deadline)
            BotUtil.waitMs(this, deadline - System.currentTimeMillis());
        return matchesStarted >= n;
    }

    public synchronized boolean awaitEnded(int n, long timeoutMs) {
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (matchesEnded < n && !closed && System.currentTimeMillis() < deadline)
            BotUtil.waitMs(this, deadline - System.currentTimeMillis());
        return matchesEnded >= n;
    }

    public synchronized boolean isPlaying() {
        return playing && !closed;
    }

    public synchronized boolean isClosed() {
        return closed;
    }

    public synchronized String getRoomCode() {
        return roomCode;
    }

    public synchronized int[] collectedView() {
        return collectedBy.clone();
    }

    public synchronized int getFlips() {
        return flips;
    }

    public synchronized int getTimeouts() {
        return timeouts;
    }

    public synchronized int getRejects(String reason) {
        return rejects.getOrDefault(reason, 0);
    }

    public synchronized ArrayList<Long> getLatencies() {
        return new ArrayList<>(latenciesNs);
    }
}
