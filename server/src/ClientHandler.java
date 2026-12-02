import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

// One per phone: reads command lines from the socket and calls the Lobby and
// the Room. Replies go through the player's Outbox, never directly to the socket.
public class ClientHandler extends Thread {
    private static int nextId = 1;

    private final Socket socket;
    private final Lobby lobby;
    private Outbox outbox;
    private Player player = null;
    private Room room = null;

    public ClientHandler(Socket socket, Lobby lobby) {
        this.socket = socket;
        this.lobby = lobby;
    }

    private static synchronized int newId() {
        return nextId++;
    }

    public void run() {
        String who = socket.getInetAddress().getHostAddress();
        System.out.println("connected " + who);
        try {
            BufferedReader in = new BufferedReader(
                    new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
            PrintWriter out = new PrintWriter(
                    new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8));
            outbox = new Outbox(Config.OUTBOX_SIZE, out);
            if (!Config.DIRECT_WRITE)
                new ClientWriter(outbox, out, socket).start();

            String line;
            while ((line = in.readLine()) != null) {
                line = line.trim();
                if (!line.isEmpty())
                    handle(line.split("\\s+"));
            }
        } catch (IOException e) {
            // phone disconnected
        } finally {
            leaveRoom();
            if (outbox != null)
                outbox.close();
            try {
                socket.close();
            } catch (IOException e) {
            }
            System.out.println("disconnected " + who);
        }
    }

    private void handle(String[] w) {
        String cmd = w[0].toUpperCase();
        if (cmd.equals("HELLO")) {
            if (player != null) {
                outbox.put("ERROR ALREADY_HELLO");
                return;
            }
            player = new Player(newId(), cleanName(w), outbox);
            outbox.put("WELCOME " + player.id);
            return;
        }
        if (player == null) {
            outbox.put("ERROR SAY_HELLO_FIRST");
            return;
        }
        if (cmd.equals("CREATE")) {
            if (room != null) {
                outbox.put("ERROR ALREADY_IN_ROOM");
                return;
            }
            room = lobby.createRoom(player);
        } else if (cmd.equals("JOIN") && w.length > 1) {
            if (room != null) {
                outbox.put("ERROR ALREADY_IN_ROOM");
                return;
            }
            Room r = lobby.find(w[1].toUpperCase());
            if (r == null) {
                outbox.put("ERROR NO_SUCH_ROOM");
                return;
            }
            String err = r.join(player);
            if (err != null)
                outbox.put("ERROR " + err);
            else
                room = r;
        } else if (cmd.equals("LEAVE")) {
            leaveRoom();
            outbox.put("LEFT");
        } else if (room == null) {
            outbox.put("ERROR NOT_IN_ROOM");
        } else if (cmd.equals("START")) {
            String err = room.start(player);
            if (err != null)
                outbox.put("ERROR " + err);
        } else if (cmd.equals("STOP")) {
            String err = room.stop(player);
            if (err != null)
                outbox.put("ERROR " + err);
        } else if (cmd.equals("FLIP") && w.length > 1) {
            try {
                room.flip(player, Integer.parseInt(w[1]));
            } catch (NumberFormatException e) {
                outbox.put("ERROR BAD_CARD");
            }
        } else {
            outbox.put("ERROR UNKNOWN_COMMAND");
        }
    }

    private void leaveRoom() {
        if (room == null)
            return;
        Room r = room;
        room = null;
        r.leave(player);       // takes the Room lock, then releases it
        lobby.removeIfEmpty(r); // then Lobby -> Room, never Room -> Lobby
    }

    // Names go into messages separated by spaces, ':' and ',', so keep only safe characters.
    private static String cleanName(String[] w) {
        String name = "";
        for (int i = 1; i < w.length; i++)
            name += w[i];
        name = name.replaceAll("[^A-Za-z0-9_]", "");
        if (name.length() > 12)
            name = name.substring(0, 12);
        return name.isEmpty() ? "player" : name;
    }
}
