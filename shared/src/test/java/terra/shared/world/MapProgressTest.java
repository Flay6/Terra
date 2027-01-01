package terra.shared.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import terra.shared.data.GameData;
import terra.shared.world.MapProgress.Status;

class MapProgressTest {
    private final WorldMap map = new WorldMap(42, GameData.load().worldMap());

    @Test
    void onlyNeighborsOfTheBaseAreOpenAtFirst() {
        MapProgress progress = new MapProgress(1);
        map.nodes(1).forEach(node -> assertEquals(Status.OPEN, progress.status(map, node)));
        for (int level = 2; level < 30; level++) {
            map.nodes(level).forEach(node -> assertEquals(Status.LOCKED, progress.status(map, node)));
        }
        assertEquals(1, progress.suggestion(map).level());
    }

    @Test
    void completedNodeOpensExactlyItsNeighbors() {
        for (MapNode done : map.nodes(5)) {
            MapProgress progress = new MapProgress(1);
            assertTrue(progress.complete(done.id()));
            assertFalse(progress.complete(done.id()));
            List<MapNode> neighbors = map.neighbors(done);
            for (int level = 2; level < 10; level++) {
                for (MapNode node : map.nodes(level)) {
                    Status expected = node.equals(done) ? Status.COMPLETED
                            : neighbors.contains(node) ? Status.OPEN : Status.LOCKED;
                    assertEquals(expected, progress.status(map, node), node.toString());
                }
            }
            assertEquals(6, progress.suggestion(map).level());
            assertEquals(Status.OPEN, progress.status(map, progress.suggestion(map)));
        }
    }

    /** Wer immer nur dem Vorschlag folgt, kommt beliebig weit. */
    @Test
    void followingTheSuggestionLeadsEverFurther() {
        MapProgress progress = new MapProgress(1);
        for (int level = 1; level <= 500; level++) {
            MapNode target = progress.suggestion(map);
            assertEquals(level, target.level());
            assertEquals(Status.OPEN, progress.status(map, target));
            progress.complete(target.id());
        }
        assertEquals(500, progress.completed().size());
    }

    @Test
    void freeLevelsAreOpenWithoutProgress() {
        MapProgress progress = new MapProgress(30);
        map.nodes(30).forEach(node -> assertEquals(Status.OPEN, progress.status(map, node)));
        map.nodes(31).forEach(node -> assertEquals(Status.LOCKED, progress.status(map, node)));
        assertEquals(30, progress.suggestion(map).level());
        assertEquals(WorldMap.MAX_LEVEL, new MapProgress(WorldMap.MAX_LEVEL).suggestion(map).level());
        assertThrows(IllegalArgumentException.class, () -> new MapProgress(0));
        assertThrows(IllegalArgumentException.class, () -> new MapProgress(WorldMap.MAX_LEVEL + 1));
    }
}
