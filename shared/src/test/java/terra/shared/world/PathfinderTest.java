package terra.shared.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Deque;

import org.junit.jupiter.api.Test;

import terra.shared.core.SplitMix64;
import terra.shared.world.Pathfinder.Tile;

class PathfinderTest {
    /** 9x9 Tiles mit einer Mauer bei x = 4, offen nur ganz oben. */
    private static TileMap wall(boolean open) {
        TileType[] tiles = new TileType[81];
        Arrays.fill(tiles, TileType.GRASS);
        for (int y = 0; y < (open ? 8 : 9); y++) {
            tiles[y * 9 + 4] = TileType.ROCK;
        }
        return new TileMap(9, 9, tiles, 0, 0);
    }

    @Test
    void walksAroundObstacle() {
        Deque<Tile> path = new Pathfinder(wall(true)).find(2, 0, 6, 0, 1000);
        assertTrue(path.contains(new Tile(4, 8)));
        assertEquals(new Tile(6, 0), path.getLast());
    }

    @Test
    void reportsMissingWayAndRespectsLimit() {
        assertTrue(new Pathfinder(wall(false)).find(2, 0, 6, 0, 1000).isEmpty());
        assertTrue(new Pathfinder(wall(true)).find(2, 0, 6, 0, 5).isEmpty());
        assertTrue(new Pathfinder(wall(true)).find(2, 0, 4, 0, 1000).isEmpty());
        assertTrue(new Pathfinder(wall(true)).find(2, 0, 2, 0, 1000).isEmpty());
    }

    @Test
    void everyStepIsWalkableOnRealMaps() {
        for (long seed = 0; seed < 10; seed++) {
            TileMap map = TestMapGenerator.generate(seed);
            Pathfinder pathfinder = new Pathfinder(map);
            SplitMix64 random = new SplitMix64(seed);
            for (int i = 0; i < 20; i++) {
                int goalX = random.nextInt(map.width());
                int goalY = random.nextInt(map.height());
                Deque<Tile> path = pathfinder.find(map.spawnTileX(), map.spawnTileY(), goalX, goalY, 100_000);
                Tile before = new Tile(map.spawnTileX(), map.spawnTileY());
                for (Tile tile : path) {
                    assertTrue(Math.abs(tile.x() - before.x()) <= 1 && Math.abs(tile.y() - before.y()) <= 1);
                    assertFalse(map.isSolid(tile.x(), tile.y()) || map.isSolid(tile.x(), before.y())
                            || map.isSolid(before.x(), tile.y()));
                    before = tile;
                }
            }
        }
    }
}
