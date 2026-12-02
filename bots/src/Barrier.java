// Reusable barrier monitor: lets all bots tap at the same moment (E2).
public class Barrier {
    private final int parties;
    private int waiting = 0;
    private int generation = 0;

    public Barrier(int parties) {
        this.parties = parties;
    }

    public synchronized void await() {
        int myGeneration = generation;
        waiting++;
        if (waiting == parties) {
            waiting = 0;
            generation++;
            notifyAll();
            return;
        }
        // while, not if (Lecture 3).
        while (myGeneration == generation)
            BotUtil.waitMs(this, 1000);
    }
}
