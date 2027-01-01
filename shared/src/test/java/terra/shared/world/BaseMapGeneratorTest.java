package terra.shared.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import terra.shared.base.BuildingType;

class BaseMapGeneratorTest {
    private static final int SEEDS = 300;

    @Test
    void sameSeedGivesSameMap() {
        for (long seed = 0; seed < 20; seed++) {
            assertEquals(BaseMapGenerator.generate(seed).checksum(), BaseMapGenerator.generate(seed).checksum());
        }
        assertNotEquals(BaseMapGenerator.generate(1).checksum(), BaseMapGenerator.generate(2).checksum());
    }

    /** Schlägt fehl, wenn sich der Generator ändert. Dann muss auch die Protokollversion steigen. */
    @Test
    void mapForKnownSeedNeverChanges() {
        assertEquals(-1135764058, BaseMapGenerator.generate(42).checksum());
    }

    @Test
    void everyFreeTileIsReachableFromSpawn() {
        for (long seed = 0; seed < SEEDS; seed++) {
            TileMap map = BaseMapGenerator.generate(seed);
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

    /** Auf jeder Karte stehen alle Gebäude, und jeder Eingang ist vom Startpunkt aus erreichbar. */
    @Test
    void everyBuildingHasItsPlot() {
        for (long seed = 0; seed < SEEDS; seed++) {
            TileMap map = BaseMapGenerator.generate(seed);
            int tiles = 0;
            for (int y = 0; y < map.height(); y++) {
                for (int x = 0; x < map.width(); x++) {
                    BuildingType type = BuildingType.at(map, x, y);
                    TileType expected = type == BuildingType.PORTAL ? TileType.PORTAL : TileType.BUILDING;
                    assertEquals(type != null, map.get(x, y) == expected && type != null
                            || map.get(x, y) == TileType.BUILDING, x + "," + y);
                    tiles += type == null ? 0 : 1;
                }
            }
            assertEquals(5 * 15 + 1, tiles);
            for (BuildingType type : BuildingType.values()) {
                int doorX = map.spawnTileX() + type.left() + type.width() / 2;
                int doorY = map.spawnTileY() + type.bottom() - 1;
                assertEquals(TileType.PATH, map.get(doorX, doorY), type + " bei Seed " + seed);
            }
        }
    }

    @Test
    void edgeIsClosed() {
        for (long seed = 0; seed < SEEDS; seed++) {
            TileMap map = BaseMapGenerator.generate(seed);
            for (int x = 0; x < map.width(); x++) {
                assertTrue(map.isSolid(x, 0) && map.isSolid(x, map.height() - 1));
            }
            for (int y = 0; y < map.height(); y++) {
                assertTrue(map.isSolid(0, y) && map.isSolid(map.width() - 1, y));
            }
        }
    }
}
