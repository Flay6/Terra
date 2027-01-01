package terra.server.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;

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
import terra.shared.net.ProtocolException;
import terra.shared.world.BaseMapGenerator;
import terra.shared.world.WorldMap;
import terra.shared.world.TileMap;

class GameServerTest {
    static final GameData DATA = GameData.load();

    private final GameServer server = new GameServer(42, DATA);

    @Test
    void welcomesClientWithSeedAndChecksum() throws ProtocolException {
        Connection client = join();
        List<Message.FromServer> messages = receive(client);
        Message.Welcome welcome = assertInstanceOf(Message.Welcome.class, messages.getFirst());
        assertEquals(42, welcome.worldSeed());
        assertEquals(new WorldMap(42, DATA.worldMap()).checksum(), welcome.worldMapChecksum());
        Message.EnterArea area = area(messages);
        assertEquals(0, area.node());
        assertEquals(BaseMapGenerator.generate(42).checksum(), area.mapChecksum());
    }

    @Test
    void rejectsWrongVersionWithReason() throws ProtocolException {
        Connection client = connect();
        send(client, new Message.Hello(MessageCodec.PROTOCOL_VERSION + 1, 0, "x", UUID.randomUUID(),
                hello("x").publicKey()));
        server.tick();
        assertDisconnected(client, DisconnectReason.WRONG_VERSION);
    }

    @Test
    void rejectsInputBeforeHelloDoubleHelloAndGarbage() throws ProtocolException {
        Connection early = connect();
        send(early, inputs(1, 0));
        server.tick();
        assertDisconnected(early, DisconnectReason.INVALID_MESSAGE);

        Connection twice = join();
        send(twice, hello("Anna"));
        server.tick();
        assertDisconnected(twice, DisconnectReason.INVALID_MESSAGE);

        Connection garbage = join();
        garbage.send(new byte[] {2, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 1, 127}, Delivery.UNRELIABLE);
        server.tick();
        assertDisconnected(garbage, DisconnectReason.INVALID_MESSAGE);
    }

    @Test
    void rejectsFifthPlayer() throws ProtocolException {
        for (int i = 0; i < MessageCodec.MAX_PLAYERS; i++) {
            assertTrue(join().isOpen());
        }
        assertDisconnected(join(), DisconnectReason.SERVER_FULL);
    }

    @Test
    void confirmsProcessedInputAndMovesPlayer() throws ProtocolException {
        Connection client = join();
        PlayerState start = area(receive(client)).state();
        for (int sequence = 1; sequence <= 10; sequence++) {
            send(client, inputs(sequence, InputButtons.RIGHT));
            server.tick();
        }
        server.tick();
        Message.Snapshot snapshot = lastSnapshot(client);
        assertEquals(10, snapshot.lastInputSequence());
        assertEquals(start.x() + 10 * DATA.player().speed() / 60, state(snapshot).x(), 0.01f);
    }

    @Test
    void floodingInputsDoesNotMakePlayerFaster() throws ProtocolException {
        Connection client = join();
        PlayerState start = area(receive(client)).state();
        int sequence = 1;
        int ticks = 60;
        for (int tick = 0; tick < ticks; tick++) {
            for (int i = 0; i < 4; i++) {
                send(client, inputs(sequence++, InputButtons.RIGHT));
            }
            server.tick();
        }
        float distance = state(lastSnapshot(client)).x() - start.x();
        float allowed = (ticks + 1) * DATA.player().speed() / 60;
        assertTrue(distance > 0 && distance <= allowed + 0.01f, distance + " statt höchstens " + allowed);
    }

    @Test
    void repeatedSequenceIsIgnored() throws ProtocolException {
        Connection client = join();
        PlayerState start = area(receive(client)).state();
        for (int i = 0; i < 10; i++) {
            send(client, inputs(1, InputButtons.RIGHT));
            server.tick();
        }
        server.tick();
        assertEquals(start.x() + DATA.player().speed() / 60,
                state(lastSnapshot(client)).x(), 0.001f);
    }

    @Test
    void floodingMessagesDisconnects() throws ProtocolException {
        Connection client = join();
        for (int tick = 0; tick < 60 && client.isOpen(); tick++) {
            for (int i = 0; i < 30; i++) {
                send(client, inputs(1, 0));
            }
            server.tick();
        }
        assertDisconnected(client, DisconnectReason.TOO_MANY_MESSAGES);
    }

    @Test
    void silentConnectionIsClosed() throws ProtocolException {
        Connection client = connect();
        for (int tick = 0; tick < GameServer.LOGIN_TIMEOUT_TICKS + 10; tick++) {
            server.tick();
        }
        assertDisconnected(client, DisconnectReason.LOGIN_TIMEOUT);
    }

    @Test
    void differentGameDataIsRejected() throws ProtocolException {
        Connection client = connect();
        send(client, new Message.Hello(MessageCodec.PROTOCOL_VERSION, DATA.checksum() + 1, "Anna",
                UUID.randomUUID(), hello("x").publicKey()));
        server.tick();
        assertDisconnected(client, DisconnectReason.WRONG_DATA);
    }

    @Test
    void everyoneLearnsAboutJoiningAndLeaving() throws ProtocolException {
        Connection first = join("Anna");
        assertTrue(receive(first).contains(new Message.PlayerJoined(1, 0, "Anna")));
        Connection second = join("Anna");
        Message.PlayerJoined joined = new Message.PlayerJoined(2, 1, "Anna-2");
        assertTrue(receive(first).contains(joined));
        assertTrue(receive(second).containsAll(List.of(new Message.PlayerJoined(1, 0, "Anna"), joined)));
        first.close();
        server.tick();
        assertTrue(receive(second).contains(new Message.PlayerLeft(1)));
        join("Ben");
        assertTrue(receive(second).contains(new Message.PlayerJoined(3, 0, "Ben")));
    }

    @Test
    void playersStartOnDifferentFreeSpots() throws ProtocolException {
        for (int seed = 0; seed < 50; seed++) {
            TileMap map = BaseMapGenerator.generate(seed);
            GameServer other = new GameServer(seed, DATA);
            Set<PlayerState> spots = new HashSet<>();
            for (int i = 0; i < MessageCodec.MAX_PLAYERS; i++) {
                MemoryConnection.Pair pair = MemoryConnection.createPair();
                other.accept(pair.server());
                logIn(other, pair.client(), "Anna", TestIdentity.create());
                PlayerState state = area(receive(pair.client())).state();
                assertTrue(spots.add(state));
                assertFalse(map.isSolid((int) state.x() / 16, (int) state.y() / 16));
            }
        }
    }

    @Test
    void snapshotsContainOnlyChangesSinceConfirmation() throws ProtocolException {
        Connection first = join();
        Connection second = join();
        server.tick();
        Message.Snapshot full = lastSnapshot(first);
        assertEquals(0, full.baseTick());
        assertEquals(2, full.players().changed().size());

        send(first, new Message.Inputs(1, full.tick(), List.of(new Message.Input(1, PlayerInput.NONE))));
        server.tick();
        server.tick();
        Message.Snapshot unchanged = lastSnapshot(first);
        assertEquals(full.tick(), unchanged.baseTick());
        assertTrue(unchanged.players().isEmpty());

        second.close();
        server.tick();
        server.tick();
        assertEquals(List.of(2), lastSnapshot(first).players().removed());

        // Eine erfundene Bestätigung darf nichts ändern, eine veraltete führt zum vollständigen Stand.
        send(first, new Message.Inputs(1, 1_000_000, List.of(new Message.Input(2, PlayerInput.NONE))));
        for (int tick = 0; tick < 200; tick++) {
            server.tick();
            receive(first);
        }
        server.tick();
        server.tick();
        Message.Snapshot late = lastSnapshot(first);
        assertEquals(0, late.baseTick());
        assertEquals(1, late.players().changed().size());
    }

    @Test
    void shutdownTellsClients() throws ProtocolException {
        Connection client = join();
        server.stop(DisconnectReason.SERVER_CLOSED);
        assertDisconnected(client, DisconnectReason.SERVER_CLOSED);
    }

    @Test
    void rejectsLoginWithoutTheRightKey() throws ProtocolException {
        TestIdentity anna = TestIdentity.create();
        join("Anna", anna);
        assertDisconnected(join("Anna", anna), DisconnectReason.ALREADY_ONLINE);

        // Ein fremder Schlüssel zu einer bekannten Kennung, mit in sich gültiger Unterschrift.
        TestIdentity thief = new TestIdentity(anna.id(), TestIdentity.create().keys());
        assertDisconnected(join("Anna", thief), DisconnectReason.WRONG_IDENTITY);

        Connection forged = connect();
        send(forged, anna.hello(DATA, "Anna"));
        server.tick();
        Message.Challenge challenge = assertInstanceOf(Message.Challenge.class, receive(forged).getLast());
        send(forged, thief.answer(challenge));
        server.tick();
        assertDisconnected(forged, DisconnectReason.WRONG_IDENTITY);

        Connection early = connect();
        send(early, anna.answer(challenge));
        server.tick();
        assertDisconnected(early, DisconnectReason.INVALID_MESSAGE);
    }

    private Connection connect() {
        MemoryConnection.Pair pair = MemoryConnection.createPair();
        server.accept(pair.server());
        return pair.client();
    }

    private Connection join() {
        return join("Anna");
    }

    private Connection join(String name) {
        return join(name, TestIdentity.create());
    }

    private Connection join(String name, TestIdentity identity) {
        Connection client = connect();
        logIn(server, client, name, identity);
        return client;
    }

    private static void logIn(GameServer server, Connection client, String name, TestIdentity identity) {
        send(client, identity.hello(DATA, name));
        server.tick();
        try {
            Message.Challenge challenge = assertInstanceOf(Message.Challenge.class, receive(client).getLast());
            send(client, identity.answer(challenge));
        } catch (ProtocolException e) {
            throw new AssertionError(e);
        }
        server.tick();
    }

    private static Message.Hello hello(String name) {
        return TestIdentity.create().hello(DATA, name);
    }

    private static Message.Inputs inputs(int sequence, int buttons) {
        return new Message.Inputs(1, 0, List.of(new Message.Input(sequence, PlayerInput.keys(buttons))));
    }

    /** Einzige Figur eines vollständigen Updates. */
    private static PlayerState state(Message.Snapshot snapshot) {
        assertEquals(0, snapshot.baseTick());
        return snapshot.players().changed().values().iterator().next();
    }

    private static Message.EnterArea area(List<Message.FromServer> messages) {
        return messages.stream().filter(Message.EnterArea.class::isInstance).map(Message.EnterArea.class::cast)
                .reduce((first, second) -> second).orElseThrow();
    }

    private static void send(Connection client, Message.FromClient message) {
        client.send(MessageCodec.encode(message), Delivery.RELIABLE);
    }

    private static List<Message.FromServer> receive(Connection client) throws ProtocolException {
        List<Message.FromServer> messages = new ArrayList<>();
        byte[] bytes;
        while ((bytes = client.poll()) != null) {
            messages.add(MessageCodec.decodeFromServer(bytes));
        }
        return messages;
    }

    private static Message.Snapshot lastSnapshot(Connection client) throws ProtocolException {
        return assertInstanceOf(Message.Snapshot.class, receive(client).getLast());
    }

    private static void assertDisconnected(Connection client, DisconnectReason reason) throws ProtocolException {
        assertFalse(client.isOpen());
        assertEquals(new Message.Disconnect(reason), receive(client).getLast());
        assertNull(client.poll());
    }
}
