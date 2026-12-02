import java.io.PrintWriter;

// Messages waiting to be written to one phone.
// A bounded buffer monitor like BoundedBufferMonitor in Lecture 3:
//   producer = the Room (puts while holding the room lock)
//   consumer = this player's ClientWriter thread (takes and writes to the socket)
//
// Difference from the lecture: put() never waits. The Room calls put() while
// holding its lock, so waiting here would let one slow phone stop the whole
// room. If the buffer is full, the phone is too slow: we close the outbox and
// the player is disconnected.
public class Outbox {
    private final String[] buffer;
    private int inBuf = 0, outBuf = 0, count = 0;
    private boolean closed = false;
    private final PrintWriter direct; // only used in the DIRECT_WRITE experiment

    public Outbox(int size, PrintWriter direct) {
        buffer = new String[size];
        this.direct = direct;
    }

    // Returns false if the message could not be queued (closed or full).
    public synchronized boolean put(String line) {
        if (closed)
            return false;
        if (Config.DIRECT_WRITE) {
            // Experiment E5: write right here, inside the caller's room lock.
            direct.print(line + "\n");
            direct.flush();
            return true;
        }
        if (count == buffer.length) { // phone is too slow, give up on it
            closed = true;
            notifyAll();
            return false;
        }
        buffer[inBuf] = line;
        inBuf = (inBuf + 1) % buffer.length;
        count++;
        if (count == 1) // the writer may be waiting for an empty buffer
            notifyAll();
        return true;
    }

    // Waits for the next message. Returns null once the outbox is closed.
    public synchronized String take() {
        while (count == 0 && !closed) // while, not if (Lecture 3)
            Util.myWait(this);
        if (closed)
            return null;
        String line = buffer[outBuf];
        buffer[outBuf] = null;
        outBuf = (outBuf + 1) % buffer.length;
        count--;
        return line;
    }

    public synchronized void close() {
        closed = true;
        notifyAll();
    }
}
