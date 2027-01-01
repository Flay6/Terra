package terra.client.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import terra.shared.base.BaseState;
import terra.shared.base.BuildingType;
import terra.shared.base.Resources;
import terra.shared.core.GameConstants;
import terra.shared.world.BaseMapGenerator;
import terra.shared.world.TileMap;
import terra.shared.world.TileType;

class SceneryTest {
    @Test
    void sameSeedGivesSameScenery() {
        assertEquals(props(42), props(42));
        assertNotEquals(props(42), props(43));
    }

    @Test
    void everySolidObjectStandsOnItsTile() {
        for (long seed = 0; seed < 10; seed++) {
            TileMap map = BaseMapGenerator.generate(seed);
            int expected = 0;
            for (int i = 0; i < map.width() * map.height(); i++) {
                TileType type = map.get(i % map.width(), i / map.width());
                expected += type.solid() && type != TileType.WATER && type != TileType.BUILDING ? 1 : 0;
            }
            List<Prop> solid = props(seed).stream().filter(Prop::solid).toList();
            // Das Portal ist das sechste Gebäude und steht wie im Dungeon auf einem einzelnen Tile.
            assertEquals(expected + BuildingType.values().length - 1, solid.size());
            for (Prop prop : solid) {
                TileType type = tileAt(map, prop);
                assertEquals(prop.isTree(), type == TileType.TREE, prop.toString());
                assertTrue(type.solid() && type != TileType.WATER, prop.toString());
            }
        }
    }

    @Test
    void buildingsChangeTheirLook() {
        TileMap map = BaseMapGenerator.generate(7);
        Scenery scenery = new Scenery(map, new Terrain(map, 7), 7);
        assertTrue(scenery.buildings().stream().allMatch(prop -> prop.variant() == 0));
        scenery.show(new BaseState(List.of(1, 1, 3, 4, 9, 10), Resources.NONE));
        assertEquals(List.of(1, 1, 2, 3, 4), scenery.buildings().stream().map(Prop::variant).toList());
        List<Prop> shown = new ArrayList<>();
        for (int i = 0; i < scenery.rowCount(); i++) {
            shown.addAll(scenery.row(i).stream().filter(prop -> prop.sheet().isBuilding()).toList());
        }
        assertEquals(5, shown.size());
        assertTrue(shown.containsAll(scenery.buildings()));
    }

    @Test
    void rowsAreSortedFromBackToFront() {
        TileMap map = BaseMapGenerator.generate(7);
        Scenery scenery = new Scenery(map, new Terrain(map, 7), 7);
        for (int i = 0; i < scenery.rowCount(); i++) {
            List<Prop> row = scenery.row(i);
            for (int j = 1; j < row.size(); j++) {
                assertTrue(row.get(j - 1).y() >= row.get(j).y());
            }
        }
    }

    @Test
    void middleOfWidePathStaysFree() {
        TileMap map = BaseMapGenerator.generate(42);
        Terrain terrain = new Terrain(map, 42);
        for (Prop prop : props(42)) {
            assertTrue(prop.solid() || terrain.path(prop.x(), prop.y()) < 0.5f, prop.toString());
        }
    }

    private static List<Prop> props(long seed) {
        TileMap map = BaseMapGenerator.generate(seed);
        Scenery scenery = new Scenery(map, new Terrain(map, seed), seed);
        List<Prop> all = new ArrayList<>();
        for (int i = 0; i < scenery.rowCount(); i++) {
            all.addAll(scenery.row(i));
        }
        return all;
    }

    private static TileType tileAt(TileMap map, Prop prop) {
        return map.get(prop.x() / GameConstants.TILE_SIZE, prop.y() / GameConstants.TILE_SIZE);
    }
}
