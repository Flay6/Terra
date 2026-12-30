package terra.shared.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import terra.shared.core.SplitMix64;
import terra.shared.data.GameData;
import terra.shared.data.PlayerConfig;
import terra.shared.world.Collision;
import terra.shared.world.TestMapGenerator;
import terra.shared.world.TileMap;

class PlayerMovementTest {
    private static final PlayerConfig CONFIG = GameData.load().player();

    private final TileMap map = TestMapGenerator.generate(42);
    private final PlayerMovement movement = new PlayerMovement(map, CONFIG);
    private final PlayerState start = PlayerState.standingAt(map.spawnX(), map.spawnY());

    @Test
    void movesAtConfiguredSpeed() {
        PlayerState state = start;
        for (int i = 0; i < 30; i++) {
            state = movement.step(state, InputButtons.RIGHT);
        }
        assertEquals(start.x() + CONFIG.speed() / 2, state.x(), 0.01f);
        assertEquals(start.y(), state.y());
        assertEquals(Direction.RIGHT, state.facing());
        assertTrue(state.moving());
    }

    @Test
    void diagonalIsNotFaster() {
        PlayerState state = movement.step(start, InputButtons.UP | InputButtons.LEFT);
        assertEquals(CONFIG.speed() / 60, Math.hypot(state.x() - start.x(), state.y() - start.y()), 0.001);
    }

    @Test
    void oppositeKeysCancelOut() {
        PlayerState state = movement.step(start, InputButtons.LEFT | InputButtons.RIGHT);
        assertEquals(start, state);
        assertFalse(state.moving());
    }

    @Test
    void diagonalKeepsMatchingFacing() {
        PlayerState up = movement.step(start, InputButtons.UP);
        assertEquals(Direction.UP, movement.step(up, InputButtons.UP | InputButtons.LEFT).facing());
        assertEquals(Direction.LEFT, movement.step(up, InputButtons.DOWN | InputButtons.LEFT).facing());
    }

    @Test
    void randomWalkNeverEntersSolidTiles() {
        for (long seed = 0; seed < 20; seed++) {
            TileMap walkMap = TestMapGenerator.generate(seed);
            PlayerMovement walk = new PlayerMovement(walkMap, CONFIG);
            PlayerState state = PlayerState.standingAt(walkMap.spawnX(), walkMap.spawnY());
            SplitMix64 random = new SplitMix64(seed);
            int buttons = 0;
            for (int tick = 0; tick < 20_000; tick++) {
                if (tick % 20 == 0) {
                    buttons = random.nextInt(InputButtons.ALL + 1);
                }
                state = walk.step(state, buttons);
                assertTrue(Collision.isFree(walkMap, state.x(), state.y(),
                        CONFIG.hitboxWidth(), CONFIG.hitboxHeight()), "Seed " + seed + ", Tick " + tick + ": " + state);
            }
        }
    }
}
