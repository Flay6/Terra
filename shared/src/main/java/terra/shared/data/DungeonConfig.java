package terra.shared.data;

/**
 * Werte aus {@code data/dungeons.json}.
 *
 * @param baseRooms        Räume auf Level 1
 * @param levelsPerRoom    nach so vielen Leveln kommt ein Raum dazu
 * @param maxRooms         feste Obergrenze
 * @param roomEnemies      Gegner je Kampfraum auf Level 1 für einen Spieler
 * @param levelsPerEnemy   nach so vielen Leveln kommt je Raum ein Gegner dazu
 * @param goalExtraEnemies zusätzliche Gegner im Zielraum
 * @param goalHealth       Faktor für das Leben der Gegner im Zielraum
 * @param bossHealth       dasselbe auf jedem 10. Level
 * @param eliteHealth      weiterer Faktor für alle Gegner in einem Elite-Dungeon
 * @param eliteExtraEnemies zusätzliche Gegner je Raum in einem Elite-Dungeon
 * @param treasureChambers zusätzliche Abzweige mit Truhe in einem Schatz-Dungeon, jeder bringt zwei Räume mit
 * @param trapDamage       Grundschaden der Stacheln, wächst wie der Schaden der Gegner
 * @param trapCycleTicks   Dauer eines Ablaufs aus Ruhe, Warnung und Stoß
 * @param readySeconds     so lange läuft die Bereit-Abfrage
 */
public record DungeonConfig(int baseRooms, int levelsPerRoom, int maxRooms, int roomEnemies,
                            int levelsPerEnemy, int maxRoomEnemies, int goalExtraEnemies, double goalHealth,
                            double bossHealth, double eliteHealth, int eliteExtraEnemies,
                            int treasureChambers, double trapDamage, int trapCycleTicks, int trapWarnTicks,
                            int trapActiveTicks, float readySeconds) {
    /** Weniger Räume reichen nicht für alle Raumtypen, mehr passen nicht sicher auf das Raster. */
    public static final int MIN_ROOMS = 7;
    public static final int MAX_ROOMS = 20;
    private static final int BOSS_LEVELS = 10;
    /** Kürzer ließe sich die Warnung bei 150 ms Ping nicht mehr rechtzeitig erkennen. */
    private static final int MIN_WARN_TICKS = 30;

    public int rooms(int level) {
        return Math.min(maxRooms, baseRooms + level / levelsPerRoom);
    }

    /** Gegner je Kampfraum für einen Spieler. */
    public int enemies(int level) {
        return Math.min(maxRoomEnemies, roomEnemies + level / levelsPerEnemy);
    }

    public static boolean isBossLevel(int level) {
        return level % BOSS_LEVELS == 0;
    }

    void validate() {
        range("baseRooms", baseRooms, MIN_ROOMS, MAX_ROOMS);
        range("levelsPerRoom", levelsPerRoom, 1, 10_000);
        range("maxRooms", maxRooms, baseRooms, MAX_ROOMS);
        range("roomEnemies", roomEnemies, 1, 12);
        range("levelsPerEnemy", levelsPerEnemy, 1, 10_000);
        range("maxRoomEnemies", maxRoomEnemies, roomEnemies, 12);
        range("goalExtraEnemies", goalExtraEnemies, 0, 6);
        range("goalHealth", goalHealth, 0.1, 100);
        range("bossHealth", bossHealth, 0.1, 100);
        range("eliteHealth", eliteHealth, 1, 100);
        range("eliteExtraEnemies", eliteExtraEnemies, 0, 6);
        range("treasureChambers", treasureChambers, 0, (MAX_ROOMS - maxRooms) / 2);
        range("trapDamage", trapDamage, 0, 1e9);
        range("trapWarnTicks", trapWarnTicks, MIN_WARN_TICKS, 600);
        range("trapActiveTicks", trapActiveTicks, 1, 600);
        // Zwei Gruppen stoßen abwechselnd zu, dazwischen muss Zeit zum Laufen bleiben.
        range("trapCycleTicks", trapCycleTicks, 2 * trapActiveTicks + trapWarnTicks, 6000);
        range("readySeconds", readySeconds, 5, 300);
    }

    private static void range(String name, double value, double min, double max) {
        GameData.requireInRange("dungeons.json: " + name, (float) value, (float) min, (float) max);
    }
}
