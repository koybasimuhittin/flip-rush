// Helper methods from the lecture code (Lecture 2-3).
public class Util {
    // Sleep for the given number of milliseconds; ignore interruptions.
    public static void mySleep(int ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
        }
    }

    // Wait on obj's monitor; the caller must hold obj's lock.
    public static void myWait(Object obj) {
        try {
            obj.wait();
        } catch (InterruptedException e) {
        }
    }
}
