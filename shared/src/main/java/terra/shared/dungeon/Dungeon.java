package terra.shared.dungeon;

import java.util.List;

import terra.shared.world.NodeType;
import terra.shared.world.TileMap;

/** Fertig erzeugter Dungeon. Raum 0 ist der Start, jeder andere hat genau einen Raum davor. */
public record Dungeon(int level, NodeType type, TileMap map, List<Room> rooms) {
    public Dungeon {
        rooms = List.copyOf(rooms);
    }

    public Room start() {
        return rooms.getFirst();
    }

    public Room goal() {
        return rooms.stream().filter(room -> room.type().isGoal()).findFirst().orElseThrow();
    }

    /** Raum an einer Stelle in Pixeln, in Gängen {@code null}. */
    public Room roomAt(float x, float y) {
        for (Room room : rooms) {
            if (room.contains(x, y)) {
                return room;
            }
        }
        return null;
    }
}
