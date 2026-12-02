// Only changed while holding the Room lock.
public class Card {
    public static final int HIDDEN = 0;
    public static final int HELD = 1;
    public static final int COLLECTED = 2;

    final int index;
    final String symbol;
    int state = HIDDEN;
    Player holder = null;
    int timesCollected = 0;

    Card(int index, String symbol) {
        this.index = index;
        this.symbol = symbol;
    }
}
