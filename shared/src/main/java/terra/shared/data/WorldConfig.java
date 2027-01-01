package terra.shared.data;

import terra.shared.core.GameConstants;

/**
 * Werte aus {@code data/world.json}.
 *
 * @param dayMinutes echte Minuten für einen Tag im Spiel
 * @param startHour  Uhrzeit beim Beginn einer neuen Welt
 */
public record WorldConfig(float dayMinutes, float startHour) {
    private static final double HOURS = 24;

    /** Uhrzeit von 0 bis unter 24. Der Server-Tick gibt sie vor, damit sie bei allen Spielern gleich ist. */
    public double hourAt(int serverTick) {
        double minutes = serverTick / (GameConstants.TICKS_PER_SECOND * 60.0);
        return (startHour + minutes / dayMinutes * HOURS) % HOURS;
    }

    /** Länge eines Tages in Ticks. */
    public int dayTicks() {
        return Math.round(dayMinutes * 60 * GameConstants.TICKS_PER_SECOND);
    }

    void validate() {
        GameData.requireInRange("world.json: dayMinutes", dayMinutes, 1, 1440);
        GameData.requireInRange("world.json: startHour", startHour, 0, 23.99f);
    }
}
