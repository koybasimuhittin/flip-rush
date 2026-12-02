// Helpers from the lecture code.
public class Util {
    public static void mySleep(int ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
        }
    }

    public static void myWait(Object obj) {
        try {
            obj.wait();
        } catch (InterruptedException e) {
        }
    }
}
