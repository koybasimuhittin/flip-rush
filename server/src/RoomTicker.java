// One thread per room: drives the room's timers.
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
