package terra.shared.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import terra.shared.data.GameData;
import terra.shared.data.WorldMapConfig;

class WorldMapTest {
    private static final WorldMapConfig CONFIG = GameData.load().worldMap();
    private static final int SEEDS = 200;
    private static final int LEVELS = 120;

    @Test
    void sameSeedGivesSameMapInAnyOrder() {
        for (long seed = 0; seed < 50; seed++) {
            WorldMap forwards = new WorldMap(seed, CONFIG);
            WorldMap backwards = new WorldMap(seed, CONFIG);
            List<MapNode> late = backwards.nodes(75);
            for (int level = 1; level <= 80; level++) {
                assertEquals(forwards.nodes(level), new WorldMap(seed, CONFIG).nodes(level));
            }
            assertEquals(late, forwards.nodes(75));
            assertEquals(forwards.checksum(), backwards.checksum());
            assertNotEquals(forwards.checksum(), new WorldMap(seed + 1, CONFIG).checksum());
        }
    }

    /** Schlägt fehl, wenn sich der Generator ändert. Dann muss auch die Protokollversion steigen. */
    @Test
    void mapForKnownSeedNeverChanges() {
        assertEquals(1352403177, new WorldMap(42, CONFIG).checksum());
    }

    /** Auch wenn ein beliebiger Knoten wegfällt, führt ein Weg von der Basis zu allen anderen und weiter hinaus. */
    @Test
    void everyNodeIsReachableAndCanBeBypassed() {
        for (long seed = 0; seed < SEEDS; seed++) {
            WorldMap map = new WorldMap(seed, CONFIG);
            Set<Integer> reached = new HashSet<>();
            map.nodes(1).forEach(node -> reached.add(node.id()));
            for (int level = 1; level <= LEVELS; level++) {
                List<MapNode> nodes = map.nodes(level);
                assertTrue(nodes.size() >= 2, "Ausweichweg fehlt auf Level " + level);
                Set<Integer> following = new HashSet<>();
                for (MapNode node : nodes) {
                    assertTrue(reached.contains(node.id()), "Seed " + seed + ": " + node);
                    assertFalse(node.next().isEmpty(), "Sackgasse: " + node);
                    for (int next : node.next()) {
                        assertEquals(level + 1, MapNode.levelOf(next));
                        assertNotNull(map.node(next));
                        following.add(next);
                    }
                }
                reached.addAll(following);
            }
        }
    }

    @Test
    void pathsNeverCross() {
        WorldMap map = new WorldMap(5, CONFIG);
        for (int level = 1; level < 2000; level++) {
            int highest = 0;
            for (MapNode node : map.nodes(level)) {
                assertTrue(node.next().getFirst() >= highest, "Level " + level);
                highest = node.next().getLast();
            }
        }
    }

    @Test
    void neighborsAreMutual() {
        WorldMap map = new WorldMap(9, CONFIG);
        for (int level = 1; level <= 60; level++) {
            for (MapNode node : map.nodes(level)) {
                for (MapNode other : map.neighbors(node)) {
                    assertEquals(1, Math.abs(other.level() - level));
                    assertTrue(map.neighbors(other).contains(node));
                }
            }
        }
    }

    @Test
    void everyTenthLevelIsBossAndAllTypesOccur() {
        Map<NodeType, Integer> counts = new EnumMap<>(NodeType.class);
        for (long seed = 0; seed < 50; seed++) {
            WorldMap map = new WorldMap(seed, CONFIG);
            for (int level = 1; level <= LEVELS; level++) {
                for (MapNode node : map.nodes(level)) {
                    assertEquals(level % 10 == 0, node.type() == NodeType.BOSS);
                    assertTrue(level >= CONFIG.firstSpecialLevel() || node.type() == NodeType.NORMAL);
                    counts.merge(node.type(), 1, Integer::sum);
                }
            }
        }
        assertEquals(NodeType.values().length, counts.size());
        assertTrue(counts.get(NodeType.NORMAL) > counts.get(NodeType.ELITE));
    }

    @Test
    void biomesChangeEveryTwentyLevelsAndRepeat() {
        assertEquals("forest", CONFIG.biome(1));
        assertEquals("forest", CONFIG.biome(20));
        assertEquals("cave", CONFIG.biome(21));
        assertEquals("desert", CONFIG.biome(41));
        assertEquals("ice", CONFIG.biome(61));
        assertEquals("volcano", CONFIG.biome(81));
        assertEquals("shadow", CONFIG.biome(120));
        assertEquals("forest", CONFIG.biome(121));
        assertNotNull(CONFIG.biome(WorldMap.MAX_LEVEL));
    }

    @Test
    void onlyRecentChunksStayInMemory() {
        WorldMap map = new WorldMap(3, CONFIG);
        List<MapNode> first = map.nodes(1);
        for (int level = 1; level <= 20_000; level++) {
            map.nodes(level);
            assertTrue(map.chunksInMemory() <= WorldMap.MAX_CHUNKS);
        }
        assertEquals(first, map.nodes(1));
    }

    @Test
    void mapEndsOnlyAtTheTechnicalLimit() {
        WorldMap map = new WorldMap(3, CONFIG);
        assertTrue(map.nodes(0).isEmpty());
        assertTrue(map.nodes(-7).isEmpty());
        assertTrue(map.nodes(WorldMap.MAX_LEVEL + 1).isEmpty());
        assertFalse(map.nodes(WorldMap.MAX_LEVEL - 1).getFirst().next().isEmpty());
        assertTrue(map.nodes(WorldMap.MAX_LEVEL).getFirst().next().isEmpty());
        assertNull(map.node(MapNode.BASE));
        assertNull(map.node(-1));
        assertNull(map.node(MapNode.idOf(5, 7)));
    }
}
