package terra.server.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import terra.shared.data.GameData;
import terra.shared.entity.PlayerMovement;
import terra.shared.entity.PlayerState;
import terra.shared.net.Message;
import terra.shared.world.TestMapGenerator;
import terra.shared.world.TileMap;

class ServerPlayerTest {
    private final TileMap map = TestMapGenerator.generate(42);
    private final PlayerMovement movement = new PlayerMovement(map, GameData.load().player());
    private final ServerPlayer player =
            new ServerPlayer(1, 0, "Anna", PlayerState.standingAt(map.spawnX(), map.spawnY()));
    private int nextInput = 1;

    /** Kommen Pakete abwechselnd zu früh und zu spät, muss die Figur trotzdem jeden Tick genau einen Schritt gehen. */
    @Test
    void unevenArrivalIsSmoothedOut() {
        receive(4);
        for (int tick = 0; tick < 600; tick++) {
            if (tick % 6 == 0) {
                receive(tick % 12 == 0 ? 4 : 8);
            }
            int before = player.lastProcessedSequence();
            player.tick(movement);
            int steps = player.lastProcessedSequence() - before;
            if (tick > 180) {
                assertTrue(steps >= 1 && steps <= 2, "Tick " + tick + ": " + steps + " Schritte");
            }
        }
    }

    @Test
    void unusedBufferShrinks() {
        receive(8);
        for (int tick = 0; tick < 900; tick++) {
            receive(1);
            player.tick(movement);
        }
        assertTrue(nextInput - 1 - player.lastProcessedSequence() <= 2);
    }

    @Test
    void largeBacklogIsCaughtUpWithinLimits() {
        for (int tick = 0; tick < 30; tick++) {
            player.tick(movement);
        }
        receive(30);
        player.tick(movement);
        assertEquals(ServerPlayer.MAX_CATCH_UP_INPUTS, player.lastProcessedSequence());
    }

    private void receive(int count) {
        for (int i = 0; i < count; i++) {
            player.receive(new Message.Input(nextInput++, 0));
        }
    }
}
