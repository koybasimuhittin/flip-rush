import java.io.IOException;
import java.io.PrintWriter;
import java.net.Socket;

// One per phone: takes messages from the player's Outbox and writes them to
// the socket. Only this thread writes to the socket, so lines never mix.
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
            if (out.checkError()) // the phone is gone
                break;
        }
        // Closing the socket also makes the ClientHandler's readLine() return.
        try {
            socket.close();
        } catch (IOException e) {
        }
    }
}
