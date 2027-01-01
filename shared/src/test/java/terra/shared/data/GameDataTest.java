package terra.shared.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.StringReader;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

class GameDataTest {
    @Test
    void bundledDataIsValid() {
        GameData data = GameData.load();
        assertEquals(List.of("sword", "bow", "staff"), data.weapons().stream().map(WeaponConfig::id).toList());
        assertEquals(Set.of(EnemyConfig.Behavior.MELEE, EnemyConfig.Behavior.RANGED),
                data.enemies().stream().map(EnemyConfig::behavior).collect(Collectors.toSet()));
        assertEquals(data.checksum(), GameData.load().checksum());
    }

    @Test
    void rejectsBrokenData() {
        reject("");
        reject("{");
        reject("{\"speed\": \"schnell\"}");
        reject("{\"speed\": 90, \"hitboxWidth\": 10}");
        reject("{\"speed\": 90, \"hitboxWidth\": 17, \"hitboxHeight\": 6}");
        reject("{\"speed\": 90, \"hitboxWidth\": 10, \"hitboxHeight\": 6, \"health\": 100}");
        reject("{\"speed\": -90, \"hitboxWidth\": 10, \"hitboxHeight\": 6}");
    }

    @Test
    void clockFollowsServerTicks() {
        WorldConfig world = GameData.readWorld(new StringReader("{\"dayMinutes\": 24, \"startHour\": 23}"));
        assertEquals(23, world.hourAt(0), 1e-6);
        assertEquals(0.5, world.hourAt(90 * 60), 1e-4);
        assertEquals(23, world.hourAt(24 * 60 * 60), 1e-4);
        assertThrows(DataException.class,
                () -> GameData.readWorld(new StringReader("{\"dayMinutes\": 0, \"startHour\": 8}")));
    }

    @Test
    void rejectsBrokenEnemiesAndMissingProjectiles() {
        assertThrows(DataException.class, () -> GameData.readEnemies(new StringReader("[{\"id\": \"x\"}]")));
        assertThrows(DataException.class, () -> GameData.readEnemies(new StringReader("[null]")));
        assertThrows(DataException.class, () -> GameData.readBalancing(new StringReader("{\"healthGrowth\": 9}")));
        assertThrows(DataException.class, () -> GameData.readProjectiles(new StringReader("[{\"id\": \"x\"}]")));
        GameData data = GameData.load();
        assertThrows(DataException.class, () -> new GameData(data.player(), data.world(), data.weapons(),
                data.projectiles().subList(0, 1), data.enemies(), data.balancing(),
                data.dungeon(), data.worldMap(), data.base(), data.loot()));
        assertThrows(DataException.class, () -> new GameData(data.player(), data.world(),
                List.of(data.weapons().getFirst(), data.weapons().getFirst()), data.projectiles(), data.enemies(),
                data.balancing(), data.dungeon(), data.worldMap(), data.base(), data.loot()));
    }

    @Test
    void rejectsBrokenDungeonData() {
        assertThrows(DataException.class, () -> GameData.readDungeon(new StringReader("{}")));
        assertThrows(DataException.class, () -> GameData.readDungeon(new StringReader("{\"baseRooms\": 7}")));
    }

    @Test
    void rejectsBrokenWorldMapData() {
        assertThrows(DataException.class, () -> GameData.readWorldMap(new StringReader("{}")));
        String valid = "{\"biomes\": [\"a\", \"b\"], \"levelsPerBiome\": 20, \"minNodes\": 3, \"maxNodes\": 5,"
                + " \"bossNodes\": 2, \"firstSpecialLevel\": 2, \"normalWeight\": 1}";
        assertEquals("b", GameData.readWorldMap(new StringReader(valid)).biome(40));
        for (String[] change : new String[][] {{"\"b\"", "\"a\""}, {"\"minNodes\": 3", "\"minNodes\": 1"},
            {"\"maxNodes\": 5", "\"maxNodes\": 8"}, {"\"bossNodes\": 2", "\"bossNodes\": 1"},
            {"\"normalWeight\": 1", "\"normalWeight\": 0"}}) {
            String broken = valid.replace(change[0], change[1]);
            assertThrows(DataException.class, () -> GameData.readWorldMap(new StringReader(broken)), broken);
        }
    }

    private static void reject(String json) {
        assertThrows(DataException.class, () -> GameData.readPlayer(new StringReader(json)));
    }
}
