package terra.shared.data;

/**
 * Parameter aus {@code data/balancing.json}, die Formeln dazu stehen in
 * {@link terra.shared.combat.Balancing}.
 *
 * @param healthGrowth       Faktor je Level bis {@code growthEndLevel}
 * @param healthPower        Exponent des polynomiellen Wachstums danach
 * @param damageVariance     0,1 = Schaden schwankt um 10 % nach oben und unten
 * @param coopHealth         zusätzliches Gegnerleben je weiterem Spieler, 0,6 = 60 %
 * @param coopEnemies        zusätzliche Gegner je Lager und weiterem Spieler, aufgerundet
 * @param camps              Zahl der Gegnerlager auf der Testkarte
 * @param campSize           Gegner je Lager für einen Spieler
 * @param campRespawnSeconds so lange bleibt ein geräumtes Lager leer
 */
public record BalancingConfig(double healthGrowth, double healthPower, double damageGrowth, double damagePower,
                              int growthEndLevel, double damageVariance, double coopHealth, double coopEnemies,
                              int camps, int campSize, float campRespawnSeconds) {
    void validate() {
        range("healthGrowth", healthGrowth, 1, 2);
        range("healthPower", healthPower, 0, 10);
        range("damageGrowth", damageGrowth, 1, 2);
        range("damagePower", damagePower, 0, 10);
        range("growthEndLevel", growthEndLevel, 1, 500);
        range("damageVariance", damageVariance, 0, 0.9);
        range("coopHealth", coopHealth, 0, 10);
        range("coopEnemies", coopEnemies, 0, 10);
        range("camps", camps, 0, 100);
        range("campSize", campSize, 1, 20);
        range("campRespawnSeconds", campRespawnSeconds, 1, 3600);
    }

    private static void range(String name, double value, double min, double max) {
        GameData.requireInRange("balancing.json: " + name, (float) value, (float) min, (float) max);
    }
}
