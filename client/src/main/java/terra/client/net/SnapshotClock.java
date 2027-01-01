package terra.client.net;

/**
 * Bestimmt, welchen Server-Tick der Client gerade für andere Figuren zeigt. Er liegt etwas in der
 * Vergangenheit, damit trotz Schwankungen und Verlusten fast immer zwei Zustände zum Mischen da sind.
 */
final class SnapshotClock {
    /** 100 ms: überbrückt zwei verlorene Updates in Folge. */
    static final int DELAY_TICKS = 6;
    private static final double JUMP_TICKS = 15;
    private static final double SMOOTHING = 0.1;
    /** Begrenzt das Nachstellen, damit Bewegungen nicht sichtbar schneller oder langsamer werden. */
    private static final double MAX_CHANGE = 0.2;

    private boolean started;
    private double offset;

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
        return clientTick + alpha + offset - DELAY_TICKS;
    }
}
