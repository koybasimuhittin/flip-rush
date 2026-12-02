// Small helpers for the bots, in the style of the lecture's Util.
public class BotUtil {
    public static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
        }
    }

    // Waits on obj's monitor for at most ms milliseconds (caller holds the lock).
    public static void waitMs(Object obj, long ms) {
        if (ms <= 0)
            return;
        try {
            obj.wait(ms);
        } catch (InterruptedException e) {
        }
    }
}
