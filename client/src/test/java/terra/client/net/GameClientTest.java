package terra.client.net;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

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
import terra.shared.world.MapNode;
import terra.shared.world.WorldMap;

class GameClientTest {
    private static final GameData DATA = GameData.load();

    private final MemoryConnection.Pair pair = MemoryConnection.createPair();

    /** Lange Irrfahrt mit Kollisionen, Angriffen und Rollen, aber ohne Gegner: Vorhersage und Server müssen exakt übereinstimmen. */
    @Test
    void predictionMatchesServerExactly() {
        GameServer server = new GameServer(7, TestData.PEACEFUL);
        GameClient client = new GameClient(pair.client(), TestData.PEACEFUL, "Anna", Identity.create());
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
            threaded = new GameClient(server.connect(), DATA, "Anna", Identity.create());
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
        GameClient client = new GameClient(pair.client(), DATA, "Anna", Identity.create());
        send(welcome());
        send(new Message.EnterArea(1, 0, 12345, PlayerState.spawn(0, 0, DATA.player())));
        client.tick(PlayerInput.NONE);
        assertEquals(Failure.MAP_MISMATCH, client.failure());
    }

    @Test
    void differentWorldMapIsReported() {
        GameClient client = new GameClient(pair.client(), DATA, "Anna", Identity.create());
        send(new Message.Welcome(1, 7, welcome().worldMapChecksum() + 1));
        client.tick(PlayerInput.NONE);
        assertEquals(Failure.MAP_MISMATCH, client.failure());
    }

    @Test
    void unknownNodesAreRejected() {
        WorldMap map = new WorldMap(7, DATA.worldMap());
        int missing = 0;
        while (map.node(MapNode.idOf(1, missing)) != null) {
            missing++;
        }
        for (Message.FromServer message : List.of(new Message.NodePinged(1, MapNode.idOf(1, missing)),
                new Message.EnterArea(1, MapNode.idOf(1, missing), 0, PlayerState.spawn(0, 0, DATA.player())))) {
            MemoryConnection.Pair other = MemoryConnection.createPair();
            GameClient client = new GameClient(other.client(), DATA, "Anna", Identity.create());
            other.server().send(MessageCodec.encode(welcome()), Delivery.RELIABLE);
            other.server().send(MessageCodec.encode(message), Delivery.RELIABLE);
            client.tick(PlayerInput.NONE);
            assertEquals(Failure.INVALID_MESSAGE, client.failure());
        }
    }

    /** Der Fortschritt kommt in mehreren Nachrichten und bleibt auch bei einem neuen freien Level erhalten. */
    @Test
    void progressAndPingsAreCollected() {
        WorldMap map = new WorldMap(7, DATA.worldMap());
        int first = map.nodes(1).getFirst().id();
        int second = map.nodes(2).getFirst().id();
        GameClient client = new GameClient(pair.client(), DATA, "Anna", Identity.create());
        send(welcome());
        send(new Message.PlayerJoined(2, 1, "Ben"));
        send(new Message.NodesCompleted(List.of(first)));
        send(new Message.Progress(3, second));
        send(new Message.NodesCompleted(List.of(second)));
        send(new Message.NodePinged(2, first));
        send(new Message.NodePinged(2, second));
        client.tick(PlayerInput.NONE);
        assertEquals(List.of(first, second), client.mapProgress().completed());
        assertEquals(3, client.mapProgress().freeLevel());
        assertEquals(1, client.pings().size());
        assertEquals(second, client.pings().getFirst().node());
        for (int i = 0; i < 600; i++) {
            client.tick(PlayerInput.NONE);
        }
        assertEquals(List.of(), client.pings());
    }

    private static Message.Welcome welcome() {
        return new Message.Welcome(1, 7, new WorldMap(7, DATA.worldMap()).checksum());
    }

    @Test
    void everyDisconnectReasonIsReported() {
        for (DisconnectReason reason : DisconnectReason.values()) {
            MemoryConnection.Pair other = MemoryConnection.createPair();
            GameClient target = new GameClient(other.client(), DATA, "Anna", Identity.create());
            other.server().send(MessageCodec.encode(new Message.Disconnect(reason)), Delivery.RELIABLE);
            other.server().close();
            target.tick(PlayerInput.NONE);
            assertEquals(reason.name(), target.failure().name());
        }
    }

    @Test
    void lostConnectionAndGarbageAreReported() {
        GameClient client = new GameClient(pair.client(), DATA, "Anna", Identity.create());
        pair.server().close();
        client.tick(PlayerInput.NONE);
        assertEquals(Failure.UNREACHABLE, client.failure());

        MemoryConnection.Pair running = MemoryConnection.createPair();
        GameClient playing = new GameClient(running.client(), DATA, "Anna", Identity.create());
        GameServer server = new GameServer(7, DATA);
        server.accept(running.server());
        for (int i = 0; i < 5; i++) {
            server.tick();
            playing.tick(PlayerInput.NONE);
        }
        assertEquals(Status.PLAYING, playing.status());
        running.server().close();
        while (playing.status() == Status.PLAYING) {
            playing.tick(PlayerInput.NONE);
        }
        assertEquals(Failure.CONNECTION_LOST, playing.failure());

        MemoryConnection.Pair other = MemoryConnection.createPair();
        GameClient target = new GameClient(other.client(), DATA, "Anna", Identity.create());
        other.server().send(new byte[] {77}, Connection.Delivery.RELIABLE);
        target.tick(PlayerInput.NONE);
        assertEquals(Failure.INVALID_MESSAGE, target.failure());
    }

    private void send(Message.FromServer message) {
        pair.server().send(MessageCodec.encode(message), Delivery.RELIABLE);
    }
}
