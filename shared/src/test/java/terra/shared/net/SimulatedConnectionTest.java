package terra.shared.net;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import terra.shared.net.Connection.Delivery;
import terra.shared.net.SimulatedConnection.Conditions;

class SimulatedConnectionTest {
    private static final byte[] RELIABLE = MessageCodec.encode(new Message.PlayerLeft(1));
    private static final byte[] UNRELIABLE =
            MessageCodec.encode(new Message.Snapshot(1, 0, 0, List.of(), List.of()));

    private final MemoryConnection.Pair pair = MemoryConnection.createPair();
    private long nanos = 5;
    private final SimulatedConnection connection = new SimulatedConnection(pair.client(), () -> nanos, 1);

    @Test
    void delaysBothDirectionsByHalfThePing() {
        connection.setConditions(new Conditions(100, 0, 0));
        connection.send(RELIABLE, Delivery.RELIABLE);
        pair.server().send(RELIABLE, Delivery.RELIABLE);
        assertNull(connection.poll());
        advanceMillis(49);
        assertNull(connection.poll());
        assertNull(pair.server().poll());
        advanceMillis(1);
        assertNotNull(connection.poll());
        assertNotNull(pair.server().poll());
    }

    @Test
    void losesOnlyUnreliableMessages() {
        connection.setConditions(new Conditions(0, 0, 20));
        int unreliable = 0;
        for (int i = 0; i < 5000; i++) {
            connection.send(UNRELIABLE, Delivery.UNRELIABLE);
            unreliable += pair.server().poll() == null ? 0 : 1;
            connection.send(RELIABLE, Delivery.RELIABLE);
            assertNotNull(pair.server().poll());
        }
        assertTrue(unreliable > 3800 && unreliable < 4200, "angekommen: " + unreliable);
    }

    @Test
    void keepsOrderOfReliableMessages() throws ProtocolException {
        connection.setConditions(new Conditions(50, 40, 0));
        for (int i = 0; i < 200; i++) {
            pair.server().send(MessageCodec.encode(new Message.PlayerLeft(i)), Delivery.RELIABLE);
            connection.isOpen();
            advanceMillis(1);
        }
        advanceMillis(100);
        for (int i = 0; i < 200; i++) {
            assertEquals(new Message.PlayerLeft(i), MessageCodec.decodeFromServer(connection.poll()));
        }
    }

    @Test
    void lastMessageArrivesBeforeConnectionCountsAsClosed() {
        connection.setConditions(new Conditions(100, 0, 0));
        pair.server().send(RELIABLE, Delivery.RELIABLE);
        pair.server().close();
        assertTrue(connection.isOpen());
        advanceMillis(50);
        assertNotNull(connection.poll());
        assertFalse(connection.isOpen());
    }

    private void advanceMillis(long millis) {
        nanos += millis * 1_000_000;
    }
}
