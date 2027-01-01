package terra.shared.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import terra.shared.core.Angles;
import terra.shared.core.SplitMix64;
import terra.shared.data.AttackConfig;
import terra.shared.data.GameData;
import terra.shared.data.PlayerConfig;
import terra.shared.world.Collision;
import terra.shared.world.TestMapGenerator;
import terra.shared.world.TileMap;

class PlayerMovementTest {
    private static final GameData DATA = GameData.load();
    private static final PlayerConfig CONFIG = DATA.player();

    private final TileMap map = TestMapGenerator.generate(42);
    private final PlayerMovement movement = new PlayerMovement(map, DATA);
    private final PlayerState start = PlayerState.spawn(map.spawnX(), map.spawnY(), CONFIG);

    @Test
    void movesAtConfiguredSpeed() {
        PlayerState state = start;
        for (int i = 0; i < 30; i++) {
            state = movement.step(state, PlayerInput.keys(InputButtons.RIGHT));
        }
        assertEquals(start.x() + CONFIG.speed() / 2, state.x(), 0.01f);
        assertEquals(start.y(), state.y());
        assertEquals(Direction.RIGHT, state.facing());
        assertTrue(state.moving());
    }

    @Test
    void diagonalIsNotFaster() {
        PlayerState state = movement.step(start, PlayerInput.keys(InputButtons.UP | InputButtons.LEFT));
        assertEquals(CONFIG.speed() / 60, Math.hypot(state.x() - start.x(), state.y() - start.y()), 0.001);
    }

    @Test
    void oppositeKeysCancelOut() {
        PlayerState state = movement.step(start, PlayerInput.keys(InputButtons.LEFT | InputButtons.RIGHT));
        assertEquals(start, state);
        assertFalse(state.moving());
    }

    @Test
    void diagonalKeepsMatchingFacing() {
        PlayerState up = movement.step(start, PlayerInput.keys(InputButtons.UP));
        assertEquals(Direction.UP, movement.step(up, PlayerInput.keys(InputButtons.UP | InputButtons.LEFT)).facing());
        assertEquals(Direction.LEFT, movement.step(up, PlayerInput.keys(InputButtons.DOWN | InputButtons.LEFT)).facing());
    }

    @Test
    void randomWalkNeverEntersSolidTiles() {
        for (long seed = 0; seed < 20; seed++) {
            TileMap walkMap = TestMapGenerator.generate(seed);
            PlayerMovement walk = new PlayerMovement(walkMap, DATA);
            PlayerState state = PlayerState.spawn(walkMap.spawnX(), walkMap.spawnY(), CONFIG);
            SplitMix64 random = new SplitMix64(seed);
            PlayerInput input = PlayerInput.NONE;
            for (int tick = 0; tick < 20_000; tick++) {
                if (tick % 20 == 0) {
                    input = new PlayerInput(random.nextInt(InputButtons.ALL + 1), random.nextInt(Angles.STEPS),
                            random.nextInt(DATA.weapons().size()), 0);
                }
                state = walk.step(state, input);
                assertTrue(Collision.isFree(walkMap, state.x(), state.y(),
                        CONFIG.hitboxWidth(), CONFIG.hitboxHeight()), "Seed " + seed + ", Tick " + tick + ": " + state);
            }
        }
    }

    @Test
    void attackHitsOnceAfterWindup() {
        AttackConfig attack = DATA.weapons().getFirst().attack();
        PlayerState state = movement.step(start, new PlayerInput(InputButtons.ATTACK, 1024, 0, 0));
        assertEquals(PlayerAction.ATTACK, state.action());
        int releases = 0;
        for (int tick = 1; tick <= attack.ticks(); tick++) {
            state = movement.step(state, new PlayerInput(0, 1024, 0, 0));
            releases += movement.isRelease(state) ? 1 : 0;
            assertEquals(tick == attack.windupTicks(), movement.isRelease(state));
        }
        assertEquals(1, releases);
        assertEquals(PlayerAction.NONE, state.action());
        assertEquals(Direction.UP, state.facing());
    }

    @Test
    void dodgeIsFastProtectedAndCostsStamina() {
        PlayerState state = movement.step(start, PlayerInput.keys(InputButtons.DODGE | InputButtons.RIGHT));
        assertEquals(PlayerAction.DODGE, state.action());
        assertEquals(CONFIG.stamina() - CONFIG.dodge().staminaCost(), state.stamina(), 0.01f);
        int protectedTicks = 0;
        int ticks = 0;
        while (state.action() == PlayerAction.DODGE) {
            protectedTicks += movement.isProtected(state) ? 1 : 0;
            ticks++;
            state = movement.step(state, PlayerInput.NONE);
        }
        assertEquals(CONFIG.dodge().protectedTicks(), protectedTicks);
        assertEquals(CONFIG.dodge().ticks(), ticks);
        assertEquals(start.x() + ticks * CONFIG.dodge().speed() / 60, state.x(), 0.1f);
    }

    /** Wer nur rollt, hat irgendwann keine Ausdauer mehr. Mana begrenzt den Stab ebenso. */
    @Test
    void emptyResourcesPreventActions() {
        PlayerState tired = start.withResources(CONFIG.dodge().staminaCost() - 1, 0);
        assertEquals(PlayerAction.NONE, movement.step(tired, PlayerInput.keys(InputButtons.DODGE)).action());
        PlayerInput cast = new PlayerInput(InputButtons.SPECIAL, 0, 2, 0);
        assertEquals(PlayerAction.NONE, movement.step(tired, cast).action());
        assertEquals(PlayerAction.SPECIAL, movement.step(start, cast).action());
        PlayerState rested = tired;
        for (int i = 0; i < 1200; i++) {
            rested = movement.step(rested, PlayerInput.NONE);
        }
        assertEquals(CONFIG.stamina(), rested.stamina());
        assertEquals(CONFIG.mana(), rested.mana());
    }

    @Test
    void dodgeCancelsOnlyAfterTheHit() {
        int windup = DATA.weapons().getFirst().attack().windupTicks();
        PlayerState state = movement.step(start, PlayerInput.keys(InputButtons.ATTACK));
        for (int i = 0; i < windup; i++) {
            state = movement.step(state, PlayerInput.keys(InputButtons.DODGE));
            assertEquals(PlayerAction.ATTACK, state.action());
        }
        assertEquals(PlayerAction.DODGE, movement.step(state, PlayerInput.keys(InputButtons.DODGE)).action());
    }

    @Test
    void weaponCannotChangeDuringAttackAndUnknownWeaponIsIgnored() {
        PlayerState state = movement.step(start, PlayerInput.keys(InputButtons.ATTACK));
        assertEquals(0, movement.step(state, new PlayerInput(0, 0, 1, 0)).weapon());
        assertEquals(1, movement.step(start, new PlayerInput(0, 0, 1, 0)).weapon());
        assertEquals(0, movement.step(start, new PlayerInput(0, 0, 100, 0)).weapon());
    }

    @Test
    void downedPlayerCannotAct() {
        PlayerState down = start.acting(PlayerAction.DOWNED, 5, 0);
        assertEquals(down, movement.step(down, PlayerInput.keys(InputButtons.ALL)));
    }
}
