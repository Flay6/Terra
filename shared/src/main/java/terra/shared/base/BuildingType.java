package terra.shared.base;

import java.util.Locale;

import terra.shared.core.GameConstants;
import terra.shared.world.TileMap;

/**
 * Gebäude der Heimatbasis mit ihrem festen Bauplatz. Die Reihenfolge ist Teil des Netzwerkformats, der
 * Bauplatz Teil der Karte: Ändert er sich, ändert sich auch deren Prüfsumme.
 */
public enum BuildingType {
    PORTAL(0, 4, 1, 1),
    FORGE(-12, 4, 5, 3),
    ALCHEMIST(8, 4, 5, 3),
    STORAGE(8, -5, 5, 3),
    TRAINING(4, -11, 5, 3),
    TRADER(-12, -5, 5, 3);

    public static final int MAX_LEVEL = 10;
    /** So nah in Pixeln muss man am Bauplatz stehen, um das Gebäude zu benutzen. */
    public static final double USE_RANGE = 22;

    private final int left;
    private final int bottom;
    private final int width;
    private final int height;

    /** Linke untere Ecke relativ zum Startpunkt und Größe, alles in Tiles. */
    BuildingType(int left, int bottom, int width, int height) {
        this.left = left;
        this.bottom = bottom;
        this.width = width;
        this.height = height;
    }

    /** Kennung in Spielständen, Daten und Texten. */
    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public int left() {
        return left;
    }

    public int bottom() {
        return bottom;
    }

    public int width() {
        return width;
    }

    public int height() {
        return height;
    }

    /** Gebäude auf diesem Tile der Basis oder {@code null}. */
    public static BuildingType at(TileMap base, int tileX, int tileY) {
        int x = tileX - base.spawnTileX();
        int y = tileY - base.spawnTileY();
        for (BuildingType type : values()) {
            if (x >= type.left && x < type.left + type.width && y >= type.bottom && y < type.bottom + type.height) {
                return type;
            }
        }
        return null;
    }

    /** Gebäude in Reichweite oder {@code null}. Die Bauplätze liegen weit genug auseinander für höchstens eines. */
    public static BuildingType near(TileMap base, float x, float y) {
        for (BuildingType type : values()) {
            if (type.distance(base, x, y) <= USE_RANGE) {
                return type;
            }
        }
        return null;
    }

    /** Abstand einer Stelle in Pixeln zum Rand des Bauplatzes, 0 darauf. */
    public double distance(TileMap base, float x, float y) {
        double fromX = (base.spawnTileX() + left) * (double) GameConstants.TILE_SIZE;
        double fromY = (base.spawnTileY() + bottom) * (double) GameConstants.TILE_SIZE;
        double dx = Math.max(0, Math.max(fromX - x, x - fromX - width * GameConstants.TILE_SIZE));
        double dy = Math.max(0, Math.max(fromY - y, y - fromY - height * GameConstants.TILE_SIZE));
        return Math.hypot(dx, dy);
    }
}
