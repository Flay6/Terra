package terra.client.net;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import terra.shared.data.GameData;
import terra.shared.entity.InputButtons;
import terra.shared.entity.PlayerInput;
import terra.shared.entity.PlayerMovement;
import terra.shared.entity.PlayerState;
import terra.shared.world.BaseMapGenerator;
import terra.shared.world.TileMap;

class PredictionTest {
    private static final GameData DATA = GameData.load();
    private static final PlayerInput RIGHT = PlayerInput.keys(InputButtons.RIGHT);

    private final TileMap map = BaseMapGenerator.generate(42);
    private final PlayerMovement movement = new PlayerMovement(map, DATA);
    private final PlayerState start = PlayerState.spawn(map.spawnX(), map.spawnY(), DATA.player());
    private final Prediction prediction = new Prediction(movement, start);

    @Test
    void lateConfirmationCausesNoCorrection() {
        PlayerState server = start;
        for (int i = 0; i < 20; i++) {
            prediction.tick(RIGHT);
        }
        for (int i = 0; i < 12; i++) {
            server = movement.step(server, RIGHT);
        }
        PlayerState before = prediction.state();
        prediction.reconcile(server, 12);
        assertEquals(before, prediction.state());
        assertEquals(0, prediction.corrections());
    }

    @Test
    void deviationIsCorrectedWithoutVisibleJump() {
        for (int i = 0; i < 10; i++) {
            prediction.tick(RIGHT);
        }
        float seenBefore = prediction.renderX(0.5f);
        prediction.reconcile(start, 10);
        assertEquals(start.x(), prediction.state().x());
        assertEquals(1, prediction.corrections());
        assertEquals(seenBefore, prediction.renderX(0.5f), 0.001f);
        for (int i = 0; i < 60; i++) {
            prediction.tick(PlayerInput.NONE);
        }
        assertEquals(start.x(), prediction.renderX(0.5f), 0.001f);
    }

    @Test
    void largeDeviationSnaps() {
        prediction.tick(PlayerInput.NONE);
        PlayerState far = PlayerState.spawn(start.x() + 100, start.y(), DATA.player());
        prediction.reconcile(far, 1);
        assertEquals(far.x(), prediction.renderX(1));
    }
}
