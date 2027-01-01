package terra.client.net;

/**
 * Rechnet eine Zählung des Clients in Server-Ticks um und gleicht Schwankungen der Leitung aus. Für
 * andere Figuren liegt das Ergebnis mit {@link #DELAY_TICKS} etwas in der Vergangenheit, damit trotz
 * Verlusten fast immer zwei Zustände zum Mischen da sind.
 */
final class SnapshotClock {
    /** 100 ms: überbrückt zwei verlorene Updates in Folge. */
    static final int DELAY_TICKS = 6;
    private static final double JUMP_TICKS = 15;
    private static final double SMOOTHING = 0.1;
    /** Begrenzt das Nachstellen, damit Bewegungen nicht sichtbar schneller oder langsamer werden. */
    private static final double MAX_CHANGE = 0.2;

    private final int delay;
    private boolean started;
    private double offset;

    SnapshotClock(int delay) {
        this.delay = delay;
    }

    void received(int serverTick, long clientTick) {
        double difference = serverTick - clientTick - offset;
        if (!started || Math.abs(difference) > JUMP_TICKS) {
            offset += difference;
            started = true;
        } else {
            offset += Math.clamp(difference * SMOOTHING, -MAX_CHANGE, MAX_CHANGE);
        }
    }

    double playbackTick(long clientTick, float alpha) {
        return clientTick + alpha + offset - delay;
    }
}
