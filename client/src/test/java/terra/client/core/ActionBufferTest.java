package terra.client.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import terra.shared.data.GameData;
import terra.shared.entity.InputButtons;
import terra.shared.entity.PlayerAction;
import terra.shared.entity.PlayerInput;
import terra.shared.entity.PlayerMovement;
import terra.shared.entity.PlayerState;
import terra.shared.world.BaseMapGenerator;
import terra.shared.world.TileMap;

class ActionBufferTest {
    private static final GameData DATA = GameData.load();

    private final TileMap map = BaseMapGenerator.generate(1);
    private final PlayerMovement movement = new PlayerMovement(map, DATA);
    private final ActionBuffer buffer = new ActionBuffer();
    private PlayerState state = PlayerState.spawn(map.spawnX(), map.spawnY(), DATA.player());

    @Test
    void oneTapIsOneAttack() {
        buffer.press(InputButtons.ATTACK);
        assertEquals(1, countStarts(PlayerAction.ATTACK, 90));
    }

    /** Kurz vor dem Ende eines Hiebs gedrückt, folgt der nächste ohne Lücke. */
    @Test
    void earlyTapStartsAsSoonAsPossible() {
        int length = DATA.weapons().getFirst().attack().ticks();
        buffer.press(InputButtons.ATTACK);
        assertEquals(1, countStarts(PlayerAction.ATTACK, length - 5));
        buffer.press(InputButtons.ATTACK);
        assertEquals(1, countStarts(PlayerAction.ATTACK, 60));
    }

    @Test
    void impossibleActionIsForgotten() {
        state = state.withResources(0, 0);
        buffer.press(InputButtons.DODGE);
        assertEquals(0, countStarts(PlayerAction.DODGE, 200));
    }

    private int countStarts(PlayerAction action, int ticks) {
        int starts = 0;
        for (int i = 0; i < ticks; i++) {
            state = movement.step(state, PlayerInput.keys(buffer.next(state)));
            starts += state.action() == action && state.actionTick() == 0 ? 1 : 0;
        }
        return starts;
    }
}
