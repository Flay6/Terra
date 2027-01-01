package terra.shared.dungeon;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

import terra.shared.data.DungeonConfig;
import terra.shared.data.GameData;
import terra.shared.world.NodeType;
import terra.shared.world.Pathfinder;
import terra.shared.world.Pathfinder.Tile;
import terra.shared.world.Reachability;
import terra.shared.world.TileMap;
import terra.shared.world.TileType;

class DungeonGeneratorTest {
    private static final DungeonConfig CONFIG = GameData.load().dungeon();
    private static final int[] LEVELS = {1, 2, 5, 9, 10, 17, 30, 33, 50, 100, 1000, 9999, 10_000, 1_000_000};
    private static final int SEEDS = 60;

    @Test
    void sameSeedGivesSameDungeon() {
        for (long seed = 0; seed < 20; seed++) {
            Dungeon first = DungeonGenerator.generate(seed, 3, 3, NodeType.NORMAL, CONFIG);
            Dungeon second = DungeonGenerator.generate(seed, 3, 3, NodeType.NORMAL, CONFIG);
            assertEquals(first.map().checksum(), second.map().checksum());
            assertEquals(first.rooms(), second.rooms());
            assertNotEquals(first.map().checksum(), DungeonGenerator.generate(seed, 4, 3, NodeType.NORMAL, CONFIG).map().checksum());
            assertNotEquals(first.map().checksum(), DungeonGenerator.generate(seed + 1, 3, 3, NodeType.NORMAL, CONFIG).map().checksum());
        }
    }

    /** Schlägt fehl, wenn sich der Generator ändert. Dann muss auch die Protokollversion steigen. */
    @Test
    void dungeonForKnownSeedNeverChanges() {
        assertEquals(400218553, DungeonGenerator.generate(42, 1, 1, NodeType.NORMAL, CONFIG).map().checksum());
        assertEquals(1840051689, DungeonGenerator.generate(42, 50, 50, NodeType.NORMAL, CONFIG).map().checksum());
    }

    /** Sind alle Tore offen, gibt es einen Weg vom Start zu jedem freien Tile und zum Ausgang. */
    @Test
    void everythingIsReachableOnceGatesAreOpen() {
        forEachDungeon(dungeon -> {
            TileMap map = dungeon.map().copy();
            dungeon.rooms().forEach(room -> room.gates().forEach(gate -> map.set(gate.x(), gate.y(), TileType.PATH)));
            boolean[] reached = reach(map);
            for (int i = 0; i < reached.length; i++) {
                assertEquals(!map.isSolid(i % map.width(), i / map.width()), reached[i], name(dungeon));
            }
            Tile exit = dungeon.goal().objects().getFirst();
            assertFalse(new Pathfinder(map).find(map.spawnTileX(), map.spawnTileY(), exit.x(), exit.y() - 1,
                    Integer.MAX_VALUE).isEmpty(), name(dungeon));
        });
    }

    /** Geschlossene Tore lassen sich nicht umgehen, der Raum davor ist aber immer erreichbar. */
    @Test
    void gatesReallyBlockTheRoomsBehind() {
        forEachDungeon(dungeon -> {
            for (Room locked : dungeon.rooms()) {
                if (locked.gates().isEmpty()) {
                    continue;
                }
                assertTrue(locked.type().locksExits(), name(dungeon));
                TileMap map = dungeon.map().copy();
                dungeon.rooms().stream().filter(room -> room != locked).flatMap(room -> room.gates().stream())
                        .forEach(gate -> map.set(gate.x(), gate.y(), TileType.PATH));
                boolean[] reached = reach(map);
                for (Room room : dungeon.rooms()) {
                    boolean behind = isBehind(dungeon, room, locked);
                    assertEquals(!behind, reached[room.centerY() * map.width() + room.centerX()],
                            name(dungeon) + ", Raum " + room.index() + " und Tor von " + locked.index());
                }
            }
        });
    }

    @Test
    void containsAllRoomTypesAndOneGoal() {
        forEachDungeon(dungeon -> {
            Set<RoomType> types = dungeon.rooms().stream().map(Room::type)
                    .collect(Collectors.toCollection(() -> EnumSet.noneOf(RoomType.class)));
            boolean boss = dungeon.level() % 10 == 0;
            assertEquals(boss ? RoomType.BOSS : RoomType.GOAL, dungeon.goal().type());
            assertTrue(types.containsAll(Set.of(RoomType.START, RoomType.COMBAT, RoomType.TRAP, RoomType.PUZZLE,
                    RoomType.TREASURE)), name(dungeon) + ": " + types);
            assertEquals(1, dungeon.rooms().stream().filter(room -> room.type().isGoal()).count());
            assertEquals(RoomType.START, dungeon.start().type());
        });
    }

    @Test
    void roomsHoldWhatTheirTypePromises() {
        forEachDungeon(dungeon -> {
            TileMap map = dungeon.map();
            for (Room room : dungeon.rooms()) {
                List<TileType> objects = room.objects().stream().map(tile -> map.get(tile.x(), tile.y())).toList();
                switch (room.type()) {
                    case START -> assertEquals(List.of(TileType.PORTAL), objects);
                    case TREASURE -> assertEquals(List.of(TileType.CHEST), objects);
                    case GOAL, BOSS -> assertEquals(List.of(TileType.PORTAL_CLOSED), objects);
                    case PUZZLE -> {
                        int state = 0;
                        for (int i = 0; i < objects.size(); i++) {
                            state |= objects.get(i) == TileType.RUNE_ON ? 1 << i : 0;
                        }
                        assertTrue(objects.size() >= 3);
                        assertFalse(RunePuzzle.isSolved(state, objects.size()));
                        assertTrue(RunePuzzle.solve(state, objects.size()) != null, name(dungeon));
                    }
                    case TRAP -> assertTrue(countSpikes(map, room) > 0, name(dungeon));
                    case COMBAT -> assertTrue(objects.isEmpty());
                }
            }
        });
    }

    @Test
    void sizeGrowsUpToFixedLimit() {
        int previous = 0;
        for (int level : LEVELS) {
            Dungeon dungeon = DungeonGenerator.generate(1, level, level, NodeType.NORMAL, CONFIG);
            assertEquals(CONFIG.rooms(level), dungeon.rooms().size());
            assertTrue(dungeon.rooms().size() >= previous && dungeon.rooms().size() <= CONFIG.maxRooms());
            previous = dungeon.rooms().size();
        }
        assertEquals(CONFIG.maxRooms(), previous);
        assertTrue(DungeonGenerator.generate(1, 1, 1, NodeType.NORMAL, CONFIG).rooms().size() < previous);
    }

    @Test
    void rejectsInvalidLevel() {
        assertThrows(IllegalArgumentException.class, () -> DungeonGenerator.generate(1, 0, 0, NodeType.NORMAL, CONFIG));
    }

    private static void forEachDungeon(Consumer<Dungeon> check) {
        for (int level : LEVELS) {
            for (long seed = 0; seed < SEEDS; seed++) {
                check.accept(DungeonGenerator.generate(seed, level, level, NodeType.NORMAL, CONFIG));
            }
        }
    }

    private static boolean[] reach(TileMap map) {
        return Reachability.from(map.spawnTileX(), map.spawnTileY(), map.width(), map.height(),
                i -> map.isSolid(i % map.width(), i / map.width()));
    }

    private static boolean isBehind(Dungeon dungeon, Room room, Room locked) {
        for (int parent = room.parent(); parent >= 0; parent = dungeon.rooms().get(parent).parent()) {
            if (parent == locked.index()) {
                return true;
            }
        }
        return false;
    }

    private static int countSpikes(TileMap map, Room room) {
        int count = 0;
        for (int y = room.bottom(); y < room.bottom() + room.height(); y++) {
            for (int x = room.left(); x < room.left() + room.width(); x++) {
                count += map.get(x, y).isSpikes() ? 1 : 0;
            }
        }
        return count;
    }

    private static String name(Dungeon dungeon) {
        return "Level " + dungeon.level() + ", Prüfsumme " + dungeon.map().checksum();
    }
}
