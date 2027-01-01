package terra.shared.net;

import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicInteger;

/** Begrenzte Warteschlange empfangener Nachrichten zwischen zwei Threads. */
final class Inbox {
    /** Liest die Gegenseite lange nicht (z. B. Fenster wird verschoben), verfallen unzuverlässige Nachrichten. */
    static final int MAX_WAITING_UNRELIABLE = 64;
    static final int MAX_WAITING = 1024;

    private final ConcurrentLinkedQueue<byte[]> messages = new ConcurrentLinkedQueue<>();
    private final AtomicInteger size = new AtomicInteger();

    /** Liefert {@code false}, wenn eine zuverlässige Nachricht keinen Platz mehr hat. */
    boolean add(byte[] message, Connection.Delivery delivery) {
        int waiting = size.get();
        if (delivery == Connection.Delivery.UNRELIABLE && waiting >= MAX_WAITING_UNRELIABLE) {
            return true;
        }
        if (waiting >= MAX_WAITING) {
            return false;
        }
        size.incrementAndGet();
        messages.add(message);
        return true;
    }

    byte[] poll() {
        byte[] message = messages.poll();
        if (message != null) {
            size.decrementAndGet();
        }
        return message;
    }
}
