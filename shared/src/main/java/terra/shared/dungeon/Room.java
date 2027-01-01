package terra.shared.dungeon;

import java.util.List;

import terra.shared.core.GameConstants;
import terra.shared.world.Pathfinder.Tile;

/**
 * Rechteckiger Raum, Maße in Tiles.
 *
 * @param parent  Nummer des Raums davor, -1 beim Startraum
 * @param gates   Tore zu den Räumen dahinter, sie öffnen sich gemeinsam
 * @param objects Runensteine von links nach rechts, Truhe oder Portal, je nach Raumtyp
 */
public record Room(int index, RoomType type, int left, int bottom, int width, int height, int parent,
                   List<Tile> gates, List<Tile> objects) {
    public Room {
        gates = List.copyOf(gates);
        objects = List.copyOf(objects);
    }

    public int centerX() {
        return left + width / 2;
    }

    public int centerY() {
        return bottom + height / 2;
    }

    public boolean containsTile(int tileX, int tileY) {
        return tileX >= left && tileY >= bottom && tileX < left + width && tileY < bottom + height;
    }

    /** Liegt diese Stelle in Pixeln im Raum? */
    public boolean contains(float x, float y) {
        return containsTile((int) Math.floor(x / GameConstants.TILE_SIZE), (int) Math.floor(y / GameConstants.TILE_SIZE));
    }
}
