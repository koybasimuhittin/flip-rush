// One connected phone. The game fields are only changed while holding the
// lock of the Room the player is in.
public class Player {
    final int id;
    final String name;
    final Outbox outbox;

    int score = 0;
    int first = -1;       // first open card, -1 if none
    int second = -1;      // second open card, -1 if none
    long firstAt = 0;     // when the first card was opened
    long hideAt = 0;      // > 0: a wrong pair flips back at this time
    long lockedUntil = 0; // wrong guess lockout
    long frozenUntil = 0; // FREEZE power-up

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
