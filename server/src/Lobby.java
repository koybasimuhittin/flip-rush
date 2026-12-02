import java.util.HashMap;
import java.util.Random;

// All open rooms, by room code. A monitor: every method is synchronized.
//
// Lock order rule (no circular wait, Lecture 4-1): Lobby -> Room -> Outbox.
// Lobby methods may call Room methods, but Room never calls Lobby.
public class Lobby {
    private static final String LETTERS = "ABCDEFGHJKLMNPQRSTUVWXYZ"; // no I and O
    private final HashMap<String, Room> rooms = new HashMap<>();
    private final Random random = new Random();

    // Makes a new room with a fresh code and puts the creator in it.
    public synchronized Room createRoom(Player creator) {
        String code;
        do {
            code = "";
            for (int i = 0; i < 4; i++)
                code += LETTERS.charAt(random.nextInt(LETTERS.length()));
        } while (rooms.containsKey(code));
        Room room = new Room(code);
        room.join(creator); // Lobby -> Room: allowed order
        rooms.put(code, room);
        new RoomTicker(room).start();
        System.out.println("room " + code + " created by " + creator.name);
        return room;
    }

    public synchronized Room find(String code) {
        return rooms.get(code);
    }

    // Called after a player left a room. Removes the room if nobody is left.
    public synchronized void removeIfEmpty(Room room) {
        if (room.closeIfEmpty()) { // Lobby -> Room: allowed order
            rooms.remove(room.code);
            System.out.println("room " + room.code + " closed");
        }
    }
}
