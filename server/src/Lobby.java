import java.util.HashMap;
import java.util.Random;

// All rooms by code. Lock order is always Lobby -> Room, so no circular wait (Lecture 4).
public class Lobby {
    private static final String LETTERS = "ABCDEFGHJKLMNPQRSTUVWXYZ";
    private final HashMap<String, Room> rooms = new HashMap<>();
    private final Random random = new Random();

    public synchronized Room createRoom(Player creator) {
        String code;
        do {
            code = "";
            for (int i = 0; i < 4; i++)
                code += LETTERS.charAt(random.nextInt(LETTERS.length()));
        } while (rooms.containsKey(code));
        Room room = new Room(code);
        room.join(creator);
        rooms.put(code, room);
        new RoomTicker(room).start();
        Config.log("room " + code + " created by " + creator.name);
        return room;
    }

    public synchronized Room find(String code) {
        return rooms.get(code);
    }

    public synchronized void removeIfEmpty(Room room) {
        if (room.closeIfEmpty()) {
            rooms.remove(room.code);
            Config.log("room " + room.code + " closed");
        }
    }
}
