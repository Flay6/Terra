package terra.shared.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class TestMapGeneratorTest {
    private static final int SEEDS = 300;

    @Test
    void sameSeedGivesSameMap() {
        for (long seed = 0; seed < 20; seed++) {
            assertEquals(TestMapGenerator.generate(seed).checksum(), TestMapGenerator.generate(seed).checksum());
        }
        assertNotEquals(TestMapGenerator.generate(1).checksum(), TestMapGenerator.generate(2).checksum());
    }

    /** Schlägt fehl, wenn sich der Generator ändert. Dann muss auch die Protokollversion steigen. */
    @Test
    void mapForKnownSeedNeverChanges() {
        assertEquals(-1523635916, TestMapGenerator.generate(42).checksum());
    }

    @Test
    void everyFreeTileIsReachableFromSpawn() {
        for (long seed = 0; seed < SEEDS; seed++) {
            TileMap map = TestMapGenerator.generate(seed);
            boolean[] reached = Reachability.from(map.spawnTileX(), map.spawnTileY(), map.width(), map.height(),
                    i -> map.isSolid(i % map.width(), i / map.width()));
            int free = 0;
            for (int i = 0; i < reached.length; i++) {
                boolean solid = map.isSolid(i % map.width(), i / map.width());
                assertEquals(!solid, reached[i], "Seed " + seed + ", Tile " + i);
                free += solid ? 0 : 1;
            }
            assertTrue(free > reached.length / 2, "Seed " + seed + " ist zu voll: " + free);
        }
    }

    @Test
    void edgeIsClosed() {
        for (long seed = 0; seed < SEEDS; seed++) {
            TileMap map = TestMapGenerator.generate(seed);
            for (int x = 0; x < map.width(); x++) {
                assertTrue(map.isSolid(x, 0) && map.isSolid(x, map.height() - 1));
            }
            for (int y = 0; y < map.height(); y++) {
                assertTrue(map.isSolid(0, y) && map.isSolid(map.width() - 1, y));
            }
        }
    }
}
