// Totals of the safety checks done at the end of every match (Room.checkInvariants).
// Only read by the experiments; the game itself does not need it.
public class Stats {
    private static int matches = 0;
    private static int pairs = 0;
    private static int doubleCollected = 0;
    private static int badScoreSums = 0;

    public static synchronized void matchEnded(int matchPairs, int scoreSum, int doubles) {
        matches++;
        pairs += matchPairs;
        doubleCollected += doubles;
        if (scoreSum != matchPairs)
            badScoreSums++;
    }

    public static synchronized void reset() {
        matches = pairs = doubleCollected = badScoreSums = 0;
    }

    // matches, pairs, doubleCollected, badScoreSums
    public static synchronized int[] snapshot() {
        return new int[] { matches, pairs, doubleCollected, badScoreSums };
    }
}
