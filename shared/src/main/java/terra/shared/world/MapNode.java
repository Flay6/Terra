package terra.shared.world;

import java.util.List;

/**
 * Knoten der Weltkarte, hinter dem ein Dungeon liegt.
 *
 * @param id    aus Level und Spur berechnet, immer größer als 0
 * @param level zugleich die Entfernung von der Basis
 * @param lane  Spur von 0 bis {@link #LANES} - 1, 0 liegt unten
 * @param x     Lage auf der Karte, wächst mit dem Level
 * @param y     Lage auf der Karte, wächst nach oben, 0 ist die Höhe der Basis
 * @param next  Nummern der verbundenen Knoten auf dem nächsten Level, von unten nach oben
 */
public record MapNode(int id, int level, int lane, int x, int y, NodeType type, List<Integer> next) {
    /** Steht in Nachrichten für die Basis, dort beginnen alle Wege. */
    public static final int BASE = 0;
    public static final int LANES = 7;
    private static final int LANE_BITS = 3;

    public MapNode {
        next = List.copyOf(next);
    }

    public static int idOf(int level, int lane) {
        return level << LANE_BITS | lane;
    }

    /** Level zu einer Nummer, 0 für die Basis. */
    public static int levelOf(int id) {
        return id >> LANE_BITS;
    }

    public static int laneOf(int id) {
        return id & (1 << LANE_BITS) - 1;
    }
}
