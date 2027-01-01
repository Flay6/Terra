package terra.client.net;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import terra.client.net.GameClient.Failure;
import terra.client.net.GameClient.Status;
import terra.server.core.GameServer;
import terra.server.core.LocalServer;
import terra.shared.core.Angles;
import terra.shared.core.SplitMix64;
import terra.shared.data.GameData;
import terra.shared.entity.InputButtons;
import terra.shared.entity.PlayerInput;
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

    /** Lange Irrfahrt mit Kollisionen, Angriffen und Rollen, aber ohne Gegner: Vorhersage und Server müssen exakt übereinstimmen. */
    @Test
    void predictionMatchesServerExactly() {
        GameServer server = new GameServer(7, TestData.PEACEFUL);
        GameClient client = new GameClient(pair.client(), TestData.PEACEFUL, "Anna");
        server.accept(pair.server());
        SplitMix64 random = new SplitMix64(3);
        PlayerInput input = PlayerInput.NONE;
        for (int tick = 0; tick < 20_000; tick++) {
            if (tick % 25 == 0) {
                input = new PlayerInput(random.nextInt(InputButtons.ALL + 1), random.nextInt(Angles.STEPS),
                        random.nextInt(DATA.weapons().size()), 0);
            }
            client.tick(input);
            server.tick();
        }
        assertEquals(Status.PLAYING, client.status());
        assertEquals(0, client.prediction().corrections());
        assertTrue(client.lastServerTick() > 19_900);
    }

    @Test
    void playsAgainstRealServerThread() throws InterruptedException {
        GameClient threaded;
        try (LocalServer server = LocalServer.start(7, DATA, 1)) {
            threaded = new GameClient(server.connect(), DATA, "Anna");
            long deadline = System.nanoTime() + 10_000_000_000L;
            int ticks = 0;
            while (ticks < 60 && System.nanoTime() < deadline) {
                threaded.tick(PlayerInput.keys(InputButtons.RIGHT));
                if (threaded.status() == Status.PLAYING) {
                    ticks++;
                }
                Thread.sleep(16);
            }
            assertEquals(Status.PLAYING, threaded.status());
            assertTrue(threaded.prediction().state().x() > threaded.map().spawnX() + 20);
            assertEquals(0, threaded.prediction().corrections());
        }
        threaded.tick(PlayerInput.NONE);
        assertEquals(Failure.SERVER_CLOSED, threaded.failure());
    }

    @Test
    void differentMapIsReported() {
        GameClient client = new GameClient(pair.client(), DATA, "Anna");
        send(new Message.Welcome(1, 7));
        send(new Message.EnterArea(1, 0, 12345, PlayerState.spawn(0, 0, DATA.player())));
        client.tick(PlayerInput.NONE);
        assertEquals(Failure.MAP_MISMATCH, client.failure());
    }

    @Test
    void everyDisconnectReasonIsReported() {
        for (DisconnectReason reason : DisconnectReason.values()) {
            MemoryConnection.Pair other = MemoryConnection.createPair();
            GameClient target = new GameClient(other.client(), DATA, "Anna");
            other.server().send(MessageCodec.encode(new Message.Disconnect(reason)), Delivery.RELIABLE);
            other.server().close();
            target.tick(PlayerInput.NONE);
            assertEquals(reason.name(), target.failure().name());
        }
    }

    @Test
    void lostConnectionAndGarbageAreReported() {
        GameClient client = new GameClient(pair.client(), DATA, "Anna");
        pair.server().close();
        client.tick(PlayerInput.NONE);
        assertEquals(Failure.UNREACHABLE, client.failure());

        MemoryConnection.Pair running = MemoryConnection.createPair();
        GameClient playing = new GameClient(running.client(), DATA, "Anna");
        GameServer server = new GameServer(7, DATA);
        server.accept(running.server());
        server.tick();
        playing.tick(PlayerInput.NONE);
        assertEquals(Status.PLAYING, playing.status());
        running.server().close();
        while (playing.status() == Status.PLAYING) {
            playing.tick(PlayerInput.NONE);
        }
        assertEquals(Failure.CONNECTION_LOST, playing.failure());

        MemoryConnection.Pair other = MemoryConnection.createPair();
        GameClient target = new GameClient(other.client(), DATA, "Anna");
        other.server().send(new byte[] {77}, Connection.Delivery.RELIABLE);
        target.tick(PlayerInput.NONE);
        assertEquals(Failure.INVALID_MESSAGE, target.failure());
    }

    private void send(Message.FromServer message) {
        pair.server().send(MessageCodec.encode(message), Delivery.RELIABLE);
    }
}
