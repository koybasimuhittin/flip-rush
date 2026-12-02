// One per room: drives the room's timers (wrong pairs flipping back,
// lockouts, the match clock) by calling room.tick() every TICK_MS.
public class RoomTicker extends Thread {
    private final Room room;

    public RoomTicker(Room room) {
        this.room = room;
        setDaemon(true);
    }

    public void run() {
        while (!room.isClosed()) {
            room.tick(System.currentTimeMillis());
            Util.mySleep(Config.TICK_MS);
        }
    }
}
