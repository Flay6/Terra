package terra.shared.net;

import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/** Verbindung zwischen zwei Threads desselben Programms, ohne offenen Port. */
public final class MemoryConnection implements Connection {
    /** Liest die Gegenseite lange nicht (z. B. Fenster wird verschoben), verfallen unzuverlässige Nachrichten. */
    static final int MAX_WAITING_UNRELIABLE = 64;
    static final int MAX_WAITING = 1024;

    private final Channel incoming;
    private final Channel outgoing;
    private final AtomicBoolean open;

    private MemoryConnection(Channel incoming, Channel outgoing, AtomicBoolean open) {
        this.incoming = incoming;
        this.outgoing = outgoing;
        this.open = open;
    }

    public static Pair createPair() {
        Channel toServer = new Channel();
        Channel toClient = new Channel();
        AtomicBoolean open = new AtomicBoolean(true);
        return new Pair(new MemoryConnection(toClient, toServer, open),
                new MemoryConnection(toServer, toClient, open));
    }

    @Override
    public void send(byte[] message, Delivery delivery) {
        if (!open.get()) {
            return;
        }
        int waiting = outgoing.size.get();
        if (delivery == Delivery.UNRELIABLE && waiting >= MAX_WAITING_UNRELIABLE) {
            return;
        }
        if (waiting >= MAX_WAITING) {
            close();
            return;
        }
        outgoing.size.incrementAndGet();
        outgoing.messages.add(message);
    }

    @Override
    public byte[] poll() {
        byte[] message = incoming.messages.poll();
        if (message != null) {
            incoming.size.decrementAndGet();
        }
        return message;
    }

    @Override
    public boolean isOpen() {
        return open.get();
    }

    @Override
    public void close() {
        open.set(false);
    }

    public record Pair(Connection client, Connection server) {
    }

    private static final class Channel {
        private final ConcurrentLinkedQueue<byte[]> messages = new ConcurrentLinkedQueue<>();
        private final AtomicInteger size = new AtomicInteger();
    }
}
