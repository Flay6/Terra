package terra.client.net;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import terra.shared.data.GameData;
import terra.shared.entity.InputButtons;
import terra.shared.entity.PlayerMovement;
import terra.shared.entity.PlayerState;
import terra.shared.world.TestMapGenerator;
import terra.shared.world.TileMap;

class PredictionTest {
    private final TileMap map = TestMapGenerator.generate(42);
    private final PlayerMovement movement = new PlayerMovement(map, GameData.load().player());
    private final PlayerState start = PlayerState.standingAt(map.spawnX(), map.spawnY());
    private final Prediction prediction = new Prediction(movement, start);

    @Test
    void lateConfirmationCausesNoCorrection() {
        PlayerState server = start;
        for (int i = 0; i < 20; i++) {
            prediction.tick(InputButtons.RIGHT);
        }
        for (int i = 0; i < 12; i++) {
            server = movement.step(server, InputButtons.RIGHT);
        }
        PlayerState before = prediction.state();
        prediction.reconcile(server, 12);
        assertEquals(before, prediction.state());
        assertEquals(0, prediction.corrections());
    }

    @Test
    void deviationIsCorrectedWithoutVisibleJump() {
        for (int i = 0; i < 10; i++) {
            prediction.tick(InputButtons.RIGHT);
        }
        float seenBefore = prediction.renderX(0.5f);
        prediction.reconcile(start, 10);
        assertEquals(start.x(), prediction.state().x());
        assertEquals(1, prediction.corrections());
        assertEquals(seenBefore, prediction.renderX(0.5f), 0.001f);
        for (int i = 0; i < 60; i++) {
            prediction.tick(0);
        }
        assertEquals(start.x(), prediction.renderX(0.5f), 0.001f);
    }

    @Test
    void largeDeviationSnaps() {
        prediction.tick(0);
        PlayerState far = PlayerState.standingAt(start.x() + 100, start.y());
        prediction.reconcile(far, 1);
        assertEquals(far.x(), prediction.renderX(1));
    }
}
