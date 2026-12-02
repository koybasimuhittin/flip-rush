// Sleep and timed wait helpers.
public class BotUtil {
    public static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
        }
    }

    public static void waitMs(Object obj, long ms) {
        if (ms <= 0)
            return;
        try {
            obj.wait(ms);
        } catch (InterruptedException e) {
        }
    }
}
