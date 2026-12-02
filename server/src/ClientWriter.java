import java.io.IOException;
import java.io.PrintWriter;
import java.net.Socket;

// One thread per phone: the only thread that writes to its socket.
public class ClientWriter extends Thread {
    private final Outbox outbox;
    private final PrintWriter out;
    private final Socket socket;

    public ClientWriter(Outbox outbox, PrintWriter out, Socket socket) {
        this.outbox = outbox;
        this.out = out;
        this.socket = socket;
        setDaemon(true);
    }

    public void run() {
        String line;
        while ((line = outbox.take()) != null) {
            out.print(line);
            out.print('\n');
            out.flush();
            if (out.checkError())
                break;
        }
        try {
            socket.close();
        } catch (IOException e) {
        }
    }
}
