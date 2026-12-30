package terra.server.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import terra.shared.data.GameData;
import terra.shared.entity.InputButtons;
import terra.shared.entity.PlayerState;
import terra.shared.net.Connection;
import terra.shared.net.Connection.Delivery;
import terra.shared.net.DisconnectReason;
import terra.shared.net.MemoryConnection;
import terra.shared.net.Message;
import terra.shared.net.MessageCodec;
import terra.shared.net.ProtocolException;
import terra.shared.world.TestMapGenerator;

class GameServerTest {
    private static final GameData DATA = GameData.load();

    private final GameServer server = new GameServer(42, DATA);

    @Test
    void welcomesClientWithSeedAndChecksum() throws ProtocolException {
        Connection client = join();
        Message.Welcome welcome = assertInstanceOf(Message.Welcome.class, receive(client).getFirst());
        assertEquals(42, welcome.worldSeed());
        assertEquals(TestMapGenerator.generate(42).checksum(), welcome.mapChecksum());
    }

    @Test
    void rejectsWrongVersionWithReason() throws ProtocolException {
        Connection client = connect();
        send(client, new Message.Hello(MessageCodec.PROTOCOL_VERSION + 1));
        server.tick();
        assertDisconnected(client, DisconnectReason.WRONG_VERSION);
    }

    @Test
    void rejectsInputBeforeHelloDoubleHelloAndGarbage() throws ProtocolException {
        Connection early = connect();
        send(early, new Message.Input(1, 0));
        server.tick();
        assertDisconnected(early, DisconnectReason.INVALID_MESSAGE);

        Connection twice = join();
        send(twice, new Message.Hello(MessageCodec.PROTOCOL_VERSION));
        server.tick();
        assertDisconnected(twice, DisconnectReason.INVALID_MESSAGE);

        Connection garbage = join();
        garbage.send(new byte[] {2, 0, 0, 0, 1, 127}, Delivery.UNRELIABLE);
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
        PlayerState start = ((Message.Welcome) receive(client).getFirst()).state();
        for (int sequence = 1; sequence <= 10; sequence++) {
            send(client, new Message.Input(sequence, InputButtons.RIGHT));
            server.tick();
        }
        server.tick();
        Message.Snapshot snapshot = lastSnapshot(client);
        assertEquals(10, snapshot.lastInputSequence());
        assertEquals(start.x() + 10 * DATA.player().speed() / 60, snapshot.players().getFirst().state().x(), 0.01f);
    }

    @Test
    void floodingInputsDoesNotMakePlayerFaster() throws ProtocolException {
        Connection client = join();
        PlayerState start = ((Message.Welcome) receive(client).getFirst()).state();
        int sequence = 1;
        int ticks = 40;
        for (int tick = 0; tick < ticks; tick++) {
            for (int i = 0; i < 10; i++) {
                send(client, new Message.Input(sequence++, InputButtons.RIGHT));
            }
            server.tick();
        }
        float distance = lastSnapshot(client).players().getFirst().state().x() - start.x();
        float allowed = (ticks + 1) * DATA.player().speed() / 60;
        assertTrue(distance > 0 && distance <= allowed + 0.01f, distance + " statt höchstens " + allowed);
    }

    @Test
    void repeatedSequenceIsIgnored() throws ProtocolException {
        Connection client = join();
        PlayerState start = ((Message.Welcome) receive(client).getFirst()).state();
        for (int i = 0; i < 10; i++) {
            send(client, new Message.Input(1, InputButtons.RIGHT));
            server.tick();
        }
        server.tick();
        assertEquals(start.x() + DATA.player().speed() / 60,
                lastSnapshot(client).players().getFirst().state().x(), 0.001f);
    }

    @Test
    void closedClientDisappearsFromSnapshots() throws ProtocolException {
        Connection first = join();
        Connection second = join();
        server.tick();
        assertEquals(2, lastSnapshot(first).players().size());
        second.close();
        server.tick();
        server.tick();
        assertEquals(1, lastSnapshot(first).players().size());
    }

    @Test
    void shutdownTellsClients() throws ProtocolException {
        Connection client = join();
        server.disconnectAll(DisconnectReason.SERVER_CLOSED);
        assertDisconnected(client, DisconnectReason.SERVER_CLOSED);
    }

    private Connection connect() {
        MemoryConnection.Pair pair = MemoryConnection.createPair();
        server.accept(pair.server());
        return pair.client();
    }

    private Connection join() {
        Connection client = connect();
        send(client, new Message.Hello(MessageCodec.PROTOCOL_VERSION));
        server.tick();
        return client;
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
