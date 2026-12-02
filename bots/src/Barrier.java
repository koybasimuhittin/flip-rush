// A reusable barrier written as a monitor: await() blocks until `parties`
// threads have called it, then all of them continue together.
// Used in E2 so that all bots tap the same card at (almost) the same moment.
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
        if (waiting == parties) { // last one in: open the gate
            waiting = 0;
            generation++;
            notifyAll();
            return;
        }
        while (myGeneration == generation) // while, not if (Lecture 3)
            BotUtil.waitMs(this, 1000);
    }
}
