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

// A fake phone for the experiments. It speaks the same text protocol as the
// Android app. A reader thread applies server events; the experiment thread
// that drives the bot picks cards and waits for answers.
//
// The bot is a monitor: the state below is only touched inside synchronized
// methods, and waiting threads are woken with notifyAll() (Lecture 3).
public class Bot {
    static final int CARDS = 24;

    private final Socket socket;
    private final PrintWriter out;
    private final Random random;
    private final int slowReadMs; // E5: read one line every slowReadMs (0 = normal)

    private int myId = 0;
    private String roomCode = null;
    private int matchesStarted = 0;
    private int matchesEnded = 0;
    private boolean playing = false;
    private boolean closed = false;

    private final String[] known = new String[CARDS]; // last symbol seen on each card
    private final int[] holder = new int[CARDS];      // player holding it face up, 0 = nobody
    private final int[] collectedBy = new int[CARDS]; // player who found it, 0 = nobody
    private final ArrayList<Integer> mine = new ArrayList<>(); // my face-up cards

    // the FLIP we are waiting for
    private int waitingCard = -1;
    private String outcome = null; // "WIN" or the REJECT reason
    private long sentAt = 0;

    // measurements
    final ArrayList<Long> latenciesNs = new ArrayList<>();
    private int flips = 0;
    private int timeouts = 0;
    private final HashMap<String, Integer> rejects = new HashMap<>();

    public Bot(String host, int port, long seed, int receiveBuffer, int slowReadMs) throws IOException {
        this.random = new Random(seed);
        this.slowReadMs = slowReadMs;
        socket = new Socket();
        if (receiveBuffer > 0)
            socket.setReceiveBufferSize(receiveBuffer);
        socket.connect(new InetSocketAddress(host, port), 5000);
        socket.setTcpNoDelay(true);
        out = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8));
        Thread reader = new Thread(this::readLoop);
        reader.setDaemon(true);
        reader.start();
    }

    public Bot(String host, int port, long seed) throws IOException {
        this(host, port, seed, 0, 0);
    }

    // ------------------------------------------------------------ network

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
                if (slowReadMs > 0)
                    BotUtil.sleep(slowReadMs);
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

    // ------------------------------------------------------- server events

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

    // ---------------------------------------------------------- actions

    // Sends FLIP and waits for our REVEAL or a REJECT. Returns "WIN", the
    // reject reason, or "TIMEOUT".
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

    // A simple player with perfect memory: finish a pair if it can, otherwise
    // try a known pair, otherwise open a random hidden card. -1 = nothing to do now.
    public synchronized int chooseCard() {
        if (mine.size() >= 2)
            return -1; // wrong pair still showing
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

    // Plays until the match ends or the deadline passes.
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

    // --------------------------------------------------------- waiting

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

    // ---------------------------------------------------------- results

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
