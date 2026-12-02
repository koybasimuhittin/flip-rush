import java.io.PrintWriter;

// Bounded buffer monitor (Lecture 3): the Room puts, the ClientWriter takes.
public class Outbox {
    private final String[] buffer;
    private int inBuf = 0, outBuf = 0, count = 0;
    private boolean closed = false;
    private final PrintWriter direct;

    public Outbox(int size, PrintWriter direct) {
        buffer = new String[size];
        this.direct = direct;
    }

    // Never waits, because the caller holds the room lock. Full = phone too slow, drop it.
    public synchronized boolean put(String line) {
        if (closed)
            return false;
        // Experiment E5 only: write while the caller holds the room lock.
        if (Config.DIRECT_WRITE) {
            direct.print(line + "\n");
            direct.flush();
            return true;
        }
        if (count == buffer.length) {
            closed = true;
            notifyAll();
            return false;
        }
        buffer[inBuf] = line;
        inBuf = (inBuf + 1) % buffer.length;
        count++;
        if (count == 1)
            notifyAll();
        return true;
    }

    public synchronized String take() {
        // while, not if (Lecture 3).
        while (count == 0 && !closed)
            Util.myWait(this);
        if (closed)
            return null;
        String line = buffer[outBuf];
        buffer[outBuf] = null;
        outBuf = (outBuf + 1) % buffer.length;
        count--;
        return line;
    }

    public synchronized boolean isClosed() {
        return closed;
    }

    public synchronized void close() {
        closed = true;
        notifyAll();
    }
}
