// One card of the grid. Only changed while holding the Room lock.
public class Card {
    public static final int HIDDEN = 0;
    public static final int HELD = 1;      // face up, belongs to holder
    public static final int COLLECTED = 2; // part of a found pair, never changes again

    final int index;
    final String symbol;
    int state = HIDDEN;
    Player holder = null;
    int timesCollected = 0; // must never exceed 1 (checked at the end of a match)

    Card(int index, String symbol) {
        this.index = index;
        this.symbol = symbol;
    }
}
