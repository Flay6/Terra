package terra.shared.world;

import terra.shared.core.GameConstants;

/**
 * Bewegt Rechtecke gegen feste Tiles, jede Achse für sich. Dadurch gleitet man an Wänden entlang.
 * Geprüft werden alle überquerten Tiles, deshalb kann auch eine schnelle Figur nichts überspringen.
 */
public final class Collision {
    /** Gleicht Rundungsfehler von float aus, wenn eine Kante genau auf einer Tile-Grenze liegt. */
    private static final float EPSILON = 0.001f;

    private Collision() {
    }

    /** Neue Mitte auf der x-Achse nach einer Bewegung um {@code dx}. */
    public static float moveX(TileMap map, float x, float y, float width, float height, float dx) {
        float half = width / 2;
        int bottom = tile(y - height / 2 + EPSILON);
        int top = tile(y + height / 2 - EPSILON);
        float target = x + dx;
        if (dx > 0) {
            int last = tile(target + half - EPSILON);
            for (int column = tile(x + half - EPSILON) + 1; column <= last; column++) {
                if (columnBlocked(map, column, bottom, top)) {
                    return column * GameConstants.TILE_SIZE - half;
                }
            }
        } else if (dx < 0) {
            int last = tile(target - half + EPSILON);
            for (int column = tile(x - half + EPSILON) - 1; column >= last; column--) {
                if (columnBlocked(map, column, bottom, top)) {
                    return (column + 1) * GameConstants.TILE_SIZE + half;
                }
            }
        }
        return target;
    }

    /** Neue Mitte auf der y-Achse nach einer Bewegung um {@code dy}. */
    public static float moveY(TileMap map, float x, float y, float width, float height, float dy) {
        float half = height / 2;
        int left = tile(x - width / 2 + EPSILON);
        int right = tile(x + width / 2 - EPSILON);
        float target = y + dy;
        if (dy > 0) {
            int last = tile(target + half - EPSILON);
            for (int row = tile(y + half - EPSILON) + 1; row <= last; row++) {
                if (rowBlocked(map, row, left, right)) {
                    return row * GameConstants.TILE_SIZE - half;
                }
            }
        } else if (dy < 0) {
            int last = tile(target - half + EPSILON);
            for (int row = tile(y - half + EPSILON) - 1; row >= last; row--) {
                if (rowBlocked(map, row, left, right)) {
                    return (row + 1) * GameConstants.TILE_SIZE + half;
                }
            }
        }
        return target;
    }

    /** Liegt das Rechteck vollständig auf freien Tiles? */
    public static boolean isFree(TileMap map, float x, float y, float width, float height) {
        int left = tile(x - width / 2 + EPSILON);
        int right = tile(x + width / 2 - EPSILON);
        int bottom = tile(y - height / 2 + EPSILON);
        int top = tile(y + height / 2 - EPSILON);
        for (int column = left; column <= right; column++) {
            if (columnBlocked(map, column, bottom, top)) {
                return false;
            }
        }
        return true;
    }

    private static boolean columnBlocked(TileMap map, int column, int bottom, int top) {
        for (int row = bottom; row <= top; row++) {
            if (map.isSolid(column, row)) {
                return true;
            }
        }
        return false;
    }

    private static boolean rowBlocked(TileMap map, int row, int left, int right) {
        for (int column = left; column <= right; column++) {
            if (map.isSolid(column, row)) {
                return true;
            }
        }
        return false;
    }

    private static int tile(float coordinate) {
        return (int) Math.floor(coordinate / GameConstants.TILE_SIZE);
    }
}
