import java.util.ArrayList;
import java.util.Random;

// One room = one monitor: all game state changes inside synchronized methods.
public class Room {
    private static final int LOBBY = 0;
    private static final int PLAYING = 1;
    private static final String[] NORMAL = { "A", "B", "C", "D", "E", "F", "G", "H", "I" };
    private static final String[] POWERS = { "PEEK", "FREEZE", "STEAL" };

    final String code;
    private final ArrayList<Player> players = new ArrayList<>();
    private final Random random = new Random();
    private Player host = null;
    private int phase = LOBBY;
    private boolean closed = false;

    private Card[] cards = new Card[0];
    private int pairsLeft = 0;
    private long endAt = 0;
    private int lastTimeSent = -1;
    private int seq = 0;
    private int leaverScore = 0;

    public Room(String code) {
        this.code = code;
    }

    public synchronized String join(Player p) {
        if (closed)
            return "ROOM_CLOSED";
        if (phase == PLAYING)
            return "MATCH_RUNNING";
        if (players.size() >= Config.MAX_PLAYERS)
            return "ROOM_FULL";
        p.resetRound();
        players.add(p);
        if (host == null)
            host = p;
        sendRoomInfo();
        return null;
    }

    public synchronized boolean leave(Player p) {
        if (!players.remove(p))
            return players.isEmpty();
        if (phase == PLAYING) {
            String hidden = releaseCards(p);
            if (!hidden.isEmpty())
                broadcast("HIDE " + nextSeq() + hidden);
            leaverScore += p.score;
            if (players.isEmpty())
                phase = LOBBY;
        }
        if (host == p)
            host = players.isEmpty() ? null : players.get(0);
        if (!players.isEmpty()) {
            sendRoomInfo();
            if (phase == PLAYING)
                broadcastScore();
        }
        return players.isEmpty();
    }

    public synchronized String start(Player p) {
        if (p != host)
            return "NOT_HOST";
        if (phase == PLAYING)
            return "MATCH_RUNNING";
        if (players.size() < Config.MIN_PLAYERS)
            return "NEED_" + Config.MIN_PLAYERS + "_PLAYERS";
        dealCards();
        for (Player q : players)
            q.resetRound();
        seq = 0;
        leaverScore = 0;
        long now = System.currentTimeMillis();
        endAt = now + Config.MATCH_SECONDS * 1000L;
        lastTimeSent = Config.MATCH_SECONDS;
        phase = PLAYING;
        broadcast("STARTED " + Config.ROWS + " " + Config.COLS + " " + Config.MATCH_SECONDS);
        broadcastScore();
        Config.log("room " + code + " match started with " + players.size() + " players");
        return null;
    }

    public synchronized String stop(Player p) {
        if (p != host)
            return "NOT_HOST";
        if (phase != PLAYING)
            return "NOT_PLAYING";
        endMatch();
        return null;
    }

    public void flip(Player p, int idx) {
        if (Config.UNSAFE) {
            flipUnsafe(p, idx);
            return;
        }
        // Check and take under ONE lock: two players can never both get the same card.
        synchronized (this) {
            long now = System.currentTimeMillis();
            String why = checkFlip(p, idx, now);
            if (why != null) {
                p.outbox.put("REJECT " + idx + " " + why);
                return;
            }
            takeCard(p, idx, now);
        }
    }

    // Experiment only (--unsafe): check and take in two locks, like HW1-B Bug3.
    private void flipUnsafe(Player p, int idx) {
        String why;
        synchronized (this) {
            why = checkFlip(p, idx, System.currentTimeMillis());
            if (why != null)
                p.outbox.put("REJECT " + idx + " " + why);
        }
        if (why != null)
            return;
        if (Config.RACE_WINDOW_MS > 0)
            Util.mySleep(Config.RACE_WINDOW_MS);
        synchronized (this) {
            takeCard(p, idx, System.currentTimeMillis());
        }
    }

    private String checkFlip(Player p, int idx, long now) {
        if (phase != PLAYING)
            return "NOT_PLAYING";
        if (!players.contains(p))
            return "NOT_IN_ROOM";
        if (idx < 0 || idx >= cards.length)
            return "BAD_CARD";
        if (now < p.frozenUntil)
            return "FROZEN";
        if (now < p.lockedUntil)
            return "LOCKED";
        if (p.second >= 0)
            return "BUSY";
        if (cards[idx].state != Card.HIDDEN)
            return "TAKEN";
        return null;
    }

    private void takeCard(Player p, int idx, long now) {
        if (phase != PLAYING)
            return;
        Card c = cards[idx];
        c.state = Card.HELD;
        c.holder = p;
        broadcast("REVEAL " + nextSeq() + " " + idx + " " + c.symbol + " " + p.id);

        if (p.first < 0) {
            p.first = idx;
            p.firstAt = now;
            return;
        }
        p.second = idx;
        Card a = cards[p.first];
        if (a.symbol.equals(c.symbol)) {
            collect(p, a, c, now);
        } else {
            p.hideAt = now + Config.SHOW_MS;
            p.lockedUntil = now + Config.LOCK_MS;
            broadcast("LOCK " + nextSeq() + " " + p.id + " " + Config.LOCK_MS);
        }
    }

    private void collect(Player p, Card a, Card b, long now) {
        a.state = Card.COLLECTED;
        b.state = Card.COLLECTED;
        a.holder = null;
        b.holder = null;
        a.timesCollected++;
        b.timesCollected++;
        p.first = -1;
        p.second = -1;
        p.score++;
        pairsLeft--;
        broadcast("MATCH " + nextSeq() + " " + a.index + " " + b.index + " " + p.id);
        usePower(p, a.symbol, now);
        broadcastScore();
        if (pairsLeft <= 0)
            endMatch();
    }

    // Power-ups: PEEK (only p sees), FREEZE and STEAL hit the best rival.
    private void usePower(Player p, String symbol, long now) {
        if (symbol.equals("PEEK")) {
            String list = "";
            for (Card c : cards)
                if (c.state == Card.HIDDEN)
                    list += (list.isEmpty() ? "" : ",") + c.index + ":" + c.symbol;
            p.outbox.put("PEEK " + Config.PEEK_MS + " " + list);
        } else if (symbol.equals("FREEZE")) {
            Player rival = bestRival(p);
            if (rival != null) {
                rival.frozenUntil = now + Config.FREEZE_MS;
                broadcast("FREEZE " + nextSeq() + " " + rival.id + " " + Config.FREEZE_MS);
            }
        } else if (symbol.equals("STEAL")) {
            Player rival = bestRival(p);
            if (rival != null && rival.score > 0) {
                rival.score--;
                p.score++;
                broadcast("STEAL " + nextSeq() + " " + rival.id + " " + p.id);
            }
        }
    }

    private Player bestRival(Player p) {
        Player best = null;
        for (Player q : players)
            if (q != p && (best == null || q.score > best.score))
                best = q;
        return best;
    }

    // Called by RoomTicker every TICK_MS: flips cards back, ends the match on time.
    public synchronized void tick(long now) {
        if (phase != PLAYING)
            return;
        for (Player p : players) {
            if (p.hideAt > 0 && now >= p.hideAt) {
                String hidden = releaseCards(p);
                if (!hidden.isEmpty())
                    broadcast("HIDE " + nextSeq() + hidden);
            } else if (p.first >= 0 && p.second < 0 && now - p.firstAt >= Config.HOLD_MS) {
                String hidden = releaseCards(p);
                if (!hidden.isEmpty())
                    broadcast("HIDE " + nextSeq() + hidden);
            }
        }
        int left = (int) Math.max(0, (endAt - now + 999) / 1000);
        if (left != lastTimeSent) {
            lastTimeSent = left;
            broadcast("TIME " + left);
        }
        if (now >= endAt)
            endMatch();
    }

    private String releaseCards(Player p) {
        String hidden = "";
        int[] mine = { p.first, p.second };
        for (int idx : mine) {
            if (idx >= 0 && cards[idx].state == Card.HELD && cards[idx].holder == p) {
                cards[idx].state = Card.HIDDEN;
                cards[idx].holder = null;
                hidden += " " + idx;
            }
        }
        p.first = -1;
        p.second = -1;
        p.hideAt = 0;
        return hidden;
    }

    private void endMatch() {
        phase = LOBBY;
        broadcast("END " + playerList());
        checkInvariants();
        for (Player p : players) {
            p.first = -1;
            p.second = -1;
            p.hideAt = 0;
        }
    }

    // Safety check after each match: no card collected twice, scores add up.
    private void checkInvariants() {
        int collectedCards = 0, doubleCollected = 0, scoreSum = leaverScore;
        for (Card c : cards) {
            collectedCards += c.timesCollected;
            if (c.timesCollected > 1)
                doubleCollected++;
        }
        for (Player p : players)
            scoreSum += p.score;
        boolean ok = doubleCollected == 0 && scoreSum * 2 == collectedCards;
        Stats.matchEnded(collectedCards / 2, scoreSum, doubleCollected);
        Config.log("MATCH_END room=" + code + " players=" + players.size()
                + " pairs=" + collectedCards / 2 + " scoreSum=" + scoreSum
                + " doubleCollected=" + doubleCollected + " ok=" + ok);
    }

    private void dealCards() {
        int n = Config.ROWS * Config.COLS;
        String[] symbols = new String[n];
        int k = 0;
        for (String s : POWERS) {
            symbols[k++] = s;
            symbols[k++] = s;
        }
        for (int i = 0; k < n; i++) {
            symbols[k++] = NORMAL[i % NORMAL.length];
            symbols[k++] = NORMAL[i % NORMAL.length];
        }
        for (int i = n - 1; i > 0; i--) {
            int j = random.nextInt(i + 1);
            String t = symbols[i];
            symbols[i] = symbols[j];
            symbols[j] = t;
        }
        cards = new Card[n];
        for (int i = 0; i < n; i++)
            cards[i] = new Card(i, symbols[i]);
        pairsLeft = n / 2;
    }

    // Event order number: the room is the single sequencer (Lecture 10).
    private int nextSeq() {
        return ++seq;
    }

    // Puts the line into every player's outbox; never blocks.
    private void broadcast(String line) {
        for (Player p : players)
            p.outbox.put(line);
    }

    private void broadcastScore() {
        String list = "";
        for (Player p : players)
            list += (list.isEmpty() ? "" : ",") + p.id + ":" + p.score;
        broadcast("SCORE " + nextSeq() + " " + list);
    }

    private void sendRoomInfo() {
        broadcast("ROOM " + code + " " + host.id);
        broadcast("PLAYERS " + playerList());
    }

    private String playerList() {
        String list = "";
        for (Player p : players)
            list += (list.isEmpty() ? "" : ",") + p.id + ":" + p.name + ":" + p.score;
        return list;
    }

    public synchronized boolean isClosed() {
        return closed;
    }

    public synchronized boolean closeIfEmpty() {
        if (players.isEmpty())
            closed = true;
        return closed;
    }
}
