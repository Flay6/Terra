package terra.client.render;

import java.util.EnumSet;
import java.util.Set;

import terra.shared.core.GameConstants;
import terra.shared.world.TileMap;
import terra.shared.world.TileType;

/**
 * Weiche Übergänge zwischen den Tiles. Aus den harten Kacheln werden Werte von 0 bis 1, deren Grenzen
 * durch Rauschen verzogen sind. Boden und Bewuchs benutzen dieselben Werte und passen so zusammen.
 */
final class Terrain {
    private static final int TILE = GameConstants.TILE_SIZE;
    private static final int FOREST_RADIUS = 4;
    private static final float WARP = 13;

    private final TileMap map;
    private final float[] path;
    private final float[] water;
    private final float[] forest;
    private final ValueNoise warpX;
    private final ValueNoise warpY;
    private final ValueNoise meadow;

    Terrain(TileMap map, long seed) {
        this.map = map;
        path = mask(EnumSet.of(TileType.PATH, TileType.GATE, TileType.SPIKES_A, TileType.SPIKES_B,
                TileType.BUILDING));
        water = mask(EnumSet.of(TileType.WATER));
        forest = forestAround(mask(EnumSet.of(TileType.TREE)));
        warpX = new ValueNoise(seed + 101, 0);
        warpY = new ValueNoise(seed + 102, 0);
        meadow = new ValueNoise(seed + 103, 0);
    }

    /** Ab 0,5 liegt an dieser Stelle Weg. */
    float path(float x, float y) {
        return warped(path, x, y);
    }

    /** Ab 0,5 steht an dieser Stelle Wasser. */
    float water(float x, float y) {
        return warped(water, x, y);
    }

    /** 0 auf freier Fläche, 1 mitten im dichten Wald. */
    float forest(float x, float y) {
        return sample(forest, x, y);
    }

    /** Trockene, goldene Wiese: große zusammenhängende Flächen außerhalb des Waldes. */
    float meadow(float x, float y) {
        return meadow.layered(x / 190, y / 130, 2) - forest(x, y) * 0.25f;
    }

    private float warped(float[] field, float x, float y) {
        float dx = warpX.layered(x / 26, y / 26, 2) - 0.5f;
        float dy = warpY.layered(x / 26, y / 26, 2) - 0.5f;
        return sample(field, x + dx * WARP, y + dy * WARP);
    }

    private float sample(float[] field, float x, float y) {
        float tileX = x / TILE - 0.5f;
        float tileY = y / TILE - 0.5f;
        int left = (int) Math.floor(tileX);
        int bottom = (int) Math.floor(tileY);
        float fx = tileX - left;
        float fy = tileY - bottom;
        float low = value(field, left, bottom) * (1 - fx) + value(field, left + 1, bottom) * fx;
        float high = value(field, left, bottom + 1) * (1 - fx) + value(field, left + 1, bottom + 1) * fx;
        return low * (1 - fy) + high * fy;
    }

    private float value(float[] field, int x, int y) {
        return field[Math.clamp(y, 0, map.height() - 1) * map.width() + Math.clamp(x, 0, map.width() - 1)];
    }

    private float[] mask(Set<TileType> types) {
        float[] field = new float[map.width() * map.height()];
        for (int i = 0; i < field.length; i++) {
            field[i] = types.contains(map.get(i % map.width(), i / map.width())) ? 1 : 0;
        }
        return field;
    }

    private float[] forestAround(float[] trees) {
        float[] field = new float[trees.length];
        for (int i = 0; i < field.length; i++) {
            float sum = 0;
            for (int dy = -FOREST_RADIUS; dy <= FOREST_RADIUS; dy++) {
                for (int dx = -FOREST_RADIUS; dx <= FOREST_RADIUS; dx++) {
                    float distance = (float) Math.hypot(dx, dy) / (FOREST_RADIUS + 1);
                    if (distance < 1) {
                        sum += value(trees, i % map.width() + dx, i / map.width() + dy) * (1 - distance);
                    }
                }
            }
            field[i] = Math.min(1, sum / 1.7f);
        }
        return field;
    }
}
