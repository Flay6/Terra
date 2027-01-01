package terra.shared.dungeon;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;

import org.junit.jupiter.api.Test;

import terra.shared.core.SplitMix64;
import terra.shared.data.DungeonConfig;
import terra.shared.data.GameData;
import terra.shared.world.Pathfinder.Tile;
import terra.shared.world.TileMap;
import terra.shared.world.TileType;

class DungeonRulesTest {
    private static final DungeonConfig CONFIG = GameData.load().dungeon();

    @Test
    void everyPuzzleCanBeSolvedByTouchingRunes() {
        SplitMix64 random = new SplitMix64(5);
        for (int i = 0; i < 2000; i++) {
            int stones = 3 + i % 4;
            int state = RunePuzzle.scrambled(stones, random);
            assertFalse(RunePuzzle.isSolved(state, stones));
            for (int index : RunePuzzle.solve(state, stones)) {
                state = RunePuzzle.touch(state, stones, index);
            }
            assertTrue(RunePuzzle.isSolved(state, stones));
        }
    }

    @Test
    void touchingTwiceChangesNothing() {
        assertEquals(0b00011, RunePuzzle.touch(0, 5, 0));
        assertEquals(0b01110, RunePuzzle.touch(0, 5, 2));
        assertEquals(0b11000, RunePuzzle.touch(0, 5, 4));
        assertEquals(0b10101, RunePuzzle.touch(RunePuzzle.touch(0b10101, 5, 3), 5, 3));
    }

    /** Vor jedem Stoß kommt die Warnung, und beide Gruppen sind nie gleichzeitig gefährlich. */
    @Test
    void spikesWarnBeforeTheyStrike() {
        for (TileType type : new TileType[] {TileType.SPIKES_A, TileType.SPIKES_B}) {
            int warned = 0;
            int active = 0;
            for (int tick = CONFIG.trapCycleTicks(); tick < 11 * CONFIG.trapCycleTicks(); tick++) {
                TrapCycle.Phase phase = TrapCycle.phase(CONFIG, type, tick);
                if (phase == TrapCycle.Phase.ACTIVE && TrapCycle.phase(CONFIG, type, tick - 1) != phase) {
                    assertEquals(TrapCycle.Phase.WARN, TrapCycle.phase(CONFIG, type, tick - CONFIG.trapWarnTicks()));
                }
                warned += phase == TrapCycle.Phase.WARN ? 1 : 0;
                active += phase == TrapCycle.Phase.ACTIVE ? 1 : 0;
                assertFalse(TrapCycle.phase(CONFIG, TileType.SPIKES_A, tick) == TrapCycle.Phase.ACTIVE
                        && TrapCycle.phase(CONFIG, TileType.SPIKES_B, tick) == TrapCycle.Phase.ACTIVE);
            }
            assertEquals(10 * CONFIG.trapWarnTicks(), warned);
            assertEquals(10 * CONFIG.trapActiveTicks(), active);
        }
    }

    @Test
    void nearestUsableTileIsFound() {
        TileType[] tiles = new TileType[100];
        Arrays.fill(tiles, TileType.GRASS);
        TileMap map = new TileMap(10, 10, tiles, 1, 1);
        assertNull(Usable.near(map, 80, 80));
        map.set(5, 5, TileType.CHEST);
        map.set(7, 5, TileType.RUNE_OFF);
        assertEquals(new Tile(5, 5), Usable.near(map, 88, 72));
        assertEquals(new Tile(7, 5), Usable.near(map, 120, 72));
        map.set(5, 5, TileType.CHEST_OPEN);
        assertNull(Usable.near(map, 72, 72));
        assertNull(Usable.near(map, 0, 0));
    }
}
