package terra.shared.net;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import terra.shared.net.Connection.Delivery;

class MemoryConnectionTest {
    private final MemoryConnection.Pair pair = MemoryConnection.createPair();

    @Test
    void deliversInOrderAndEvenAfterClose() {
        pair.server().send(new byte[] {1}, Delivery.RELIABLE);
        pair.server().send(new byte[] {2}, Delivery.UNRELIABLE);
        pair.server().close();
        assertFalse(pair.client().isOpen());
        assertArrayEquals(new byte[] {1}, pair.client().poll());
        assertArrayEquals(new byte[] {2}, pair.client().poll());
        assertNull(pair.client().poll());
    }

    @Test
    void unreadUnreliableMessagesAreDroppedButReliableOnesKept() {
        for (int i = 0; i < 10_000; i++) {
            pair.server().send(new byte[] {1}, Delivery.UNRELIABLE);
        }
        pair.server().send(new byte[] {2}, Delivery.RELIABLE);
        assertTrue(pair.client().isOpen());
        for (int i = 0; i < MemoryConnection.MAX_WAITING_UNRELIABLE; i++) {
            assertArrayEquals(new byte[] {1}, pair.client().poll());
        }
        assertArrayEquals(new byte[] {2}, pair.client().poll());
        assertNull(pair.client().poll());
    }
}
