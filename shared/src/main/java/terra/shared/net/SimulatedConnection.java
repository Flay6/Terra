package terra.shared.net;

import java.util.Comparator;
import java.util.PriorityQueue;
import java.util.function.LongSupplier;

import terra.shared.core.SplitMix64;

/**
 * Ahmt zum Testen eine schlechte Leitung nach. Zuverlässige Nachrichten werden nur verzögert,
 * unzuverlässige gehen auch verloren oder überholen sich. Nur ein Thread darf die Methoden aufrufen;
 * fällige Nachrichten werden bei jedem {@link #poll} weitergegeben.
 */
public final class SimulatedConnection implements Connection {
    /**
     * @param pingMillis   Hin- und Rückweg zusammen
     * @param jitterMillis zusätzliche zufällige Verzögerung je Richtung, höchstens
     * @param lossPercent  Verlust unzuverlässiger Nachrichten je Richtung
     */
    public record Conditions(int pingMillis, int jitterMillis, int lossPercent) {
        public static final Conditions PERFECT = new Conditions(0, 0, 0);
    }

    private record Delayed(long releaseNanos, long number, byte[] message, Delivery delivery) {
    }

    private static final class Line {
        private final PriorityQueue<Delayed> queue = new PriorityQueue<>(
                Comparator.comparingLong(Delayed::releaseNanos).thenComparingLong(Delayed::number));
        private long lastReliableRelease;
        private long nextNumber;
    }

    private static final long NANOS_PER_MILLI = 1_000_000;

    private final Connection inner;
    private final LongSupplier clock;
    private final long start;
    private final SplitMix64 random;
    private final Line outgoing = new Line();
    private final Line incoming = new Line();
    private Conditions conditions = Conditions.PERFECT;

    public SimulatedConnection(Connection inner, LongSupplier nanoClock, long seed) {
        this.inner = inner;
        this.clock = nanoClock;
        this.start = nanoClock.getAsLong();
        this.random = new SplitMix64(seed);
    }

    public Conditions conditions() {
        return conditions;
    }

    public void setConditions(Conditions newConditions) {
        conditions = newConditions;
    }

    @Override
    public void send(byte[] message, Delivery delivery) {
        delay(outgoing, message, delivery);
        flush();
    }

    @Override
    public byte[] poll() {
        flush();
        receive();
        return isDue(incoming) ? incoming.queue.remove().message() : null;
    }

    /** Solange noch verzögerte Nachrichten unterwegs sind, gilt die Verbindung als offen. */
    @Override
    public boolean isOpen() {
        boolean open = inner.isOpen();
        receive();
        return open || !incoming.queue.isEmpty();
    }

    @Override
    public void close() {
        incoming.queue.clear();
        inner.close();
    }

    @Override
    public Link link() {
        Link link = inner.link();
        return new Link(link.path(), link.pingMillis() + conditions.pingMillis() + conditions.jitterMillis());
    }

    private void receive() {
        byte[] message;
        while ((message = inner.poll()) != null) {
            delay(incoming, message, MessageCodec.deliveryOf(message));
        }
    }

    private void flush() {
        while (isDue(outgoing)) {
            Delayed next = outgoing.queue.remove();
            inner.send(next.message(), next.delivery());
        }
    }

    private void delay(Line line, byte[] message, Delivery delivery) {
        if (delivery == Delivery.UNRELIABLE && random.nextInt(100) < conditions.lossPercent()) {
            return;
        }
        long release = now() + conditions.pingMillis() * NANOS_PER_MILLI / 2
                + random.nextInt(conditions.jitterMillis() + 1) * NANOS_PER_MILLI;
        if (delivery == Delivery.RELIABLE) {
            release = Math.max(release, line.lastReliableRelease);
            line.lastReliableRelease = release;
        }
        line.queue.add(new Delayed(release, line.nextNumber++, message, delivery));
    }

    private boolean isDue(Line line) {
        return !line.queue.isEmpty() && line.queue.peek().releaseNanos() <= now();
    }

    private long now() {
        return clock.getAsLong() - start;
    }
}
