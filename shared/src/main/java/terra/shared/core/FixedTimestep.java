package terra.shared.core;

/**
 * Wandelt verstrichene Echtzeit in feste Ticks um. Nach einem langen Hänger werden höchstens
 * {@code maxTicksPerAdvance} Ticks nachgeholt, der Rest verfällt.
 */
public final class FixedTimestep {
    private final long tickNanos;
    private final int maxTicksPerAdvance;
    private long accumulated;

    public FixedTimestep(long tickNanos, int maxTicksPerAdvance) {
        if (tickNanos <= 0 || maxTicksPerAdvance <= 0) {
            throw new IllegalArgumentException("Tickdauer und Höchstzahl müssen positiv sein");
        }
        this.tickNanos = tickNanos;
        this.maxTicksPerAdvance = maxTicksPerAdvance;
    }

    /** Liefert die Zahl der jetzt fälligen Ticks. */
    public int advance(long elapsedNanos) {
        accumulated += Math.max(0, elapsedNanos);
        long due = accumulated / tickNanos;
        accumulated %= tickNanos;
        return (int) Math.min(due, maxTicksPerAdvance);
    }

    /** Anteil des angefangenen Ticks (0 bis unter 1), zum Glätten beim Zeichnen. */
    public float alpha() {
        return (float) ((double) accumulated / tickNanos);
    }

    public long nanosUntilNextTick() {
        return tickNanos - accumulated;
    }
}
