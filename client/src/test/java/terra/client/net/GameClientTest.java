package terra.client.net;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import terra.client.net.GameClient.Failure;
import terra.client.net.GameClient.Status;
import terra.server.core.GameServer;
import terra.server.core.LocalServer;
import terra.shared.core.SplitMix64;
import terra.shared.data.GameData;
import terra.shared.entity.InputButtons;
import terra.shared.entity.PlayerState;
import terra.shared.net.Connection;
import terra.shared.net.Connection.Delivery;
import terra.shared.net.DisconnectReason;
import terra.shared.net.MemoryConnection;
import terra.shared.net.Message;
import terra.shared.net.MessageCodec;

class GameClientTest {
    private static final GameData DATA = GameData.load();

    private final MemoryConnection.Pair pair = MemoryConnection.createPair();
    private final GameClient client = new GameClient(pair.client(), DATA, "Anna");

    /** Lange Irrfahrt mit vielen Kollisionen: Vorhersage und Server müssen exakt übereinstimmen. */
    @Test
    void predictionMatchesServerExactly() {
        GameServer server = new GameServer(7, DATA);
        server.accept(pair.server());
        SplitMix64 random = new SplitMix64(3);
        int buttons = 0;
        for (int tick = 0; tick < 20_000; tick++) {
            if (tick % 25 == 0) {
                buttons = random.nextInt(InputButtons.ALL + 1);
            }
            client.tick(buttons);
            server.tick();
        }
        assertEquals(Status.PLAYING, client.status());
        assertEquals(0, client.prediction().corrections());
        assertTrue(client.lastServerTick() > 19_900);
    }

    @Test
    void playsAgainstRealServerThread() throws InterruptedException {
        GameClient threaded;
        try (LocalServer server = LocalServer.start(7, DATA)) {
            threaded = new GameClient(server.connect(), DATA, "Anna");
            long deadline = System.nanoTime() + 10_000_000_000L;
            int ticks = 0;
            while (ticks < 60 && System.nanoTime() < deadline) {
                threaded.tick(InputButtons.RIGHT);
                if (threaded.status() == Status.PLAYING) {
                    ticks++;
                }
                Thread.sleep(16);
            }
            assertEquals(Status.PLAYING, threaded.status());
            assertTrue(threaded.prediction().state().x() > threaded.map().spawnX() + 20);
            assertEquals(0, threaded.prediction().corrections());
        }
        threaded.tick(0);
        assertEquals(Failure.SERVER_CLOSED, threaded.failure());
    }

    @Test
    void differentMapIsReported() {
        send(new Message.Welcome(1, 7, 12345, PlayerState.standingAt(0, 0)));
        client.tick(0);
        assertEquals(Failure.MAP_MISMATCH, client.failure());
    }

    @Test
    void everyDisconnectReasonIsReported() {
        for (DisconnectReason reason : DisconnectReason.values()) {
            MemoryConnection.Pair other = MemoryConnection.createPair();
            GameClient target = new GameClient(other.client(), DATA, "Anna");
            other.server().send(MessageCodec.encode(new Message.Disconnect(reason)), Delivery.RELIABLE);
            other.server().close();
            target.tick(0);
            assertEquals(reason.name(), target.failure().name());
        }
    }

    @Test
    void lostConnectionAndGarbageAreReported() {
        pair.server().close();
        client.tick(0);
        assertEquals(Failure.UNREACHABLE, client.failure());

        MemoryConnection.Pair running = MemoryConnection.createPair();
        GameClient playing = new GameClient(running.client(), DATA, "Anna");
        GameServer server = new GameServer(7, DATA);
        server.accept(running.server());
        server.tick();
        playing.tick(0);
        assertEquals(Status.PLAYING, playing.status());
        running.server().close();
        while (playing.status() == Status.PLAYING) {
            playing.tick(0);
        }
        assertEquals(Failure.CONNECTION_LOST, playing.failure());

        MemoryConnection.Pair other = MemoryConnection.createPair();
        GameClient target = new GameClient(other.client(), DATA, "Anna");
        other.server().send(new byte[] {77}, Connection.Delivery.RELIABLE);
        target.tick(0);
        assertEquals(Failure.INVALID_MESSAGE, target.failure());
    }

    private void send(Message.FromServer message) {
        pair.server().send(MessageCodec.encode(message), Delivery.RELIABLE);
    }
}
