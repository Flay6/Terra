package terra.shared.net;

import java.util.concurrent.atomic.AtomicBoolean;

/** Verbindung zwischen zwei Threads desselben Programms, ohne offenen Port. */
public final class MemoryConnection implements Connection {
    private static final Link LINK = new Link(Path.LOCAL, 0);

    private final Inbox incoming;
    private final Inbox outgoing;
    private final AtomicBoolean open;

    private MemoryConnection(Inbox incoming, Inbox outgoing, AtomicBoolean open) {
        this.incoming = incoming;
        this.outgoing = outgoing;
        this.open = open;
    }

    public static Pair createPair() {
        Inbox toServer = new Inbox();
        Inbox toClient = new Inbox();
        AtomicBoolean open = new AtomicBoolean(true);
        return new Pair(new MemoryConnection(toClient, toServer, open),
                new MemoryConnection(toServer, toClient, open));
    }

    @Override
    public void send(byte[] message, Delivery delivery) {
        if (open.get() && !outgoing.add(message, delivery)) {
            close();
        }
    }

    @Override
    public byte[] poll() {
        return incoming.poll();
    }

    @Override
    public boolean isOpen() {
        return open.get();
    }

    @Override
    public void close() {
        open.set(false);
    }

    @Override
    public Link link() {
        return LINK;
    }

    public record Pair(Connection client, Connection server) {
    }
}
