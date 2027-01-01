package terra.shared.core;

/** Feste Werte, die Server und Client gleich verwenden müssen. */
public final class GameConstants {
    public static final int TICKS_PER_SECOND = 60;
    public static final long TICK_NANOS = 1_000_000_000L / TICKS_PER_SECOND;
    public static final float TICK_SECONDS = 1f / TICKS_PER_SECOND;

    /** Zustandsupdate bei jedem 2. Tick, also 30 pro Sekunde. */
    public static final int SNAPSHOT_INTERVAL_TICKS = 2;

    public static final int TILE_SIZE = 16;

    /** Sichtbarer Ausschnitt der Welt in Pixeln, für Bild und Auswahl der gesendeten Gegner. */
    public static final int VIEW_WIDTH = 640;
    public static final int VIEW_HEIGHT = 360;

    public static int ticks(float seconds) {
        return Math.round(seconds * TICKS_PER_SECOND);
    }

    private GameConstants() {
    }
}
