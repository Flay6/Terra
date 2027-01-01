package terra.shared.dungeon;

import terra.shared.core.GameConstants;
import terra.shared.world.Pathfinder.Tile;
import terra.shared.world.TileMap;

/** Findet, was eine Figur gerade benutzen kann. Server und Anzeige im Client fragen dieselbe Regel. */
public final class Usable {
    private static final float RANGE = 30;
    private static final int TILES = 2;

    private Usable() {
    }

    /** Nächstes benutzbares Tile in Reichweite oder {@code null}. */
    public static Tile near(TileMap map, float x, float y) {
        int centerX = (int) Math.floor(x / GameConstants.TILE_SIZE);
        int centerY = (int) Math.floor(y / GameConstants.TILE_SIZE);
        Tile best = null;
        double bestDistance = RANGE;
        for (int tileY = centerY - TILES; tileY <= centerY + TILES; tileY++) {
            for (int tileX = centerX - TILES; tileX <= centerX + TILES; tileX++) {
                if (!map.contains(tileX, tileY) || !map.get(tileX, tileY).isUsable()) {
                    continue;
                }
                double distance = Math.hypot((tileX + 0.5) * GameConstants.TILE_SIZE - x,
                        (tileY + 0.5) * GameConstants.TILE_SIZE - y);
                if (distance <= bestDistance) {
                    best = new Tile(tileX, tileY);
                    bestDistance = distance;
                }
            }
        }
        return best;
    }
}
