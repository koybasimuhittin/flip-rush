// Game fields only changed while holding the Room lock.
public class Player {
    final int id;
    final String name;
    final Outbox outbox;

    int score = 0;
    int first = -1;
    int second = -1;
    long firstAt = 0;
    long hideAt = 0;
    long lockedUntil = 0;
    long frozenUntil = 0;

    Player(int id, String name, Outbox outbox) {
        this.id = id;
        this.name = name;
        this.outbox = outbox;
    }

    void resetRound() {
        score = 0;
        first = -1;
        second = -1;
        firstAt = 0;
        hideAt = 0;
        lockedUntil = 0;
        frozenUntil = 0;
    }
}
