package ch.heigvd.server;

import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Thread-safe {@link RoomRegistry} managing active rooms by 5-character alphanumeric codes.
 */
public class RoomManager implements RoomRegistry {
    private static final int ID_LENGTH = 5;
    private static final String ALPHANUMERIC = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";

    private final ConcurrentHashMap<String, Room> rooms;

    /**
     * Creates an empty room manager.
     */
    public RoomManager() {
        this.rooms = new ConcurrentHashMap<>();
    }

    /**
     * Atomically creates and registers a new room with a unique 5-character code.
     *
     * @param filename document filename associated with the new room
     * @return the newly created {@link SyncRoom}
     */
    @Override
    public SyncRoom createRoom(String filename) {
        String id;
        Room room;
        do {
            id = getRandomUniqueID();
            room = new Room(id, filename);
        } while (rooms.putIfAbsent(id, room) != null);
        return room;
    }

    /**
     * Looks up a room by its 5-character code.
     *
     * @param roomCode unique room identifier (may be {@code null})
     * @return an {@link Optional} containing the room, or empty if not found or {@code null}
     */
    @Override
    public Optional<SyncRoom> getRoom(String roomCode) {
        if (roomCode == null) return Optional.empty();
        return Optional.ofNullable(rooms.get(roomCode));
    }

    /**
     * Removes a room by its code.
     *
     * @param roomId unique room identifier (may be {@code null})
     * @return {@code true} if the room existed and was removed, {@code false} otherwise
     */
    public boolean removeRoom(String roomId) {
        if (roomId == null) return false;
        return rooms.remove(roomId) != null;
    }

    private String getRandomUniqueID() {
        StringBuilder sb = new StringBuilder(ID_LENGTH);
        for (int i = 0; i < ID_LENGTH; i++) {
            sb.append(ALPHANUMERIC.charAt(ThreadLocalRandom.current().nextInt(ALPHANUMERIC.length())));
        }
        return sb.toString();
    }
}
