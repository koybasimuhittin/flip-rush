import java.io.IOException;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.Enumeration;

// Entry point. Accepts TCP connections (Lecture 4-2) and starts one
// ClientHandler thread per phone.
//
// Threads in the server:
//   main            accept loop
//   ClientHandler   1 per phone, reads commands
//   ClientWriter    1 per phone, writes messages from the phone's Outbox
//   RoomTicker      1 per room, drives timers
public class GameServer {
    public static void main(String[] args) throws IOException {
        Config.parse(args);
        Lobby lobby = new Lobby();
        ServerSocket server = new ServerSocket(Config.PORT);

        System.out.println("Flip Rush server on port " + Config.PORT);
        for (String ip : localAddresses())
            System.out.println("  phones can connect to " + ip);
        if (Config.UNSAFE)
            System.out.println("  WARNING: --unsafe experiment mode");
        if (Config.DIRECT_WRITE)
            System.out.println("  WARNING: --direct-write experiment mode");

        serve(lobby, server);
    }

    // The accept loop. Also used by the experiments, which run the server
    // inside the same program as the bots.
    public static void serve(Lobby lobby, ServerSocket server) throws IOException {
        while (true) {
            Socket socket = server.accept();
            socket.setTcpNoDelay(true); // send small messages right away
            if (Config.SOCKET_SEND_BUFFER > 0)
                socket.setSendBufferSize(Config.SOCKET_SEND_BUFFER);
            new ClientHandler(socket, lobby).start();
        }
    }

    // The laptop's IPv4 addresses, so the user knows what to type on the phone.
    private static java.util.List<String> localAddresses() {
        java.util.List<String> list = new java.util.ArrayList<>();
        try {
            Enumeration<NetworkInterface> nis = NetworkInterface.getNetworkInterfaces();
            while (nis.hasMoreElements()) {
                NetworkInterface ni = nis.nextElement();
                if (!ni.isUp() || ni.isLoopback())
                    continue;
                Enumeration<InetAddress> addrs = ni.getInetAddresses();
                while (addrs.hasMoreElements()) {
                    InetAddress a = addrs.nextElement();
                    if (a instanceof Inet4Address)
                        list.add(a.getHostAddress() + " (" + ni.getName() + ")");
                }
            }
        } catch (IOException e) {
        }
        return list;
    }
}
