package terra.shared.combat;

import terra.shared.data.BalancingConfig;

/** Alle Formeln für Werte und Schaden. Rechnet mit {@code double}, damit auch Level 10.000 nicht überläuft. */
public final class Balancing {
    /** So viel Verteidigung halbiert den Schaden. */
    private static final double HALVING_DEFENSE = 100;

    private final BalancingConfig config;

    public Balancing(BalancingConfig config) {
        this.config = config;
    }

    /** Leben eines Gegners. Im Koop steigt es mit jedem weiteren Spieler. */
    public double enemyHealth(double base, int level, int players) {
        return base * growth(config.healthGrowth(), config.healthPower(), level)
                * (1 + config.coopHealth() * (Math.max(1, players) - 1));
    }

    /** Schaden eines Gegners, wächst langsamer als sein Leben und hängt nicht von der Spielerzahl ab. */
    public double enemyDamage(double base, int level) {
        return base * growth(config.damageGrowth(), config.damagePower(), level);
    }

    /** Gegner in einem Lager. */
    public int campSize(int players) {
        return groupSize(config.campSize(), players);
    }

    /** Größe einer Gegnergruppe, im Koop etwas mehr. */
    public int groupSize(int base, int players) {
        return base + (int) Math.ceil(config.coopEnemies() * (Math.max(1, players) - 1));
    }

    /**
     * Schaden eines Treffers.
     *
     * @param roll 0 bis 1, bestimmt die zufällige Schwankung
     */
    public double damage(double attack, double defense, double critFactor, double roll) {
        double variance = 1 + config.damageVariance() * (2 * roll - 1);
        return Math.max(1, attack * variance * critFactor * HALVING_DEFENSE / (HALVING_DEFENSE + defense));
    }

    /** Exponentiell bis {@code growthEndLevel}, danach polynomiell und ohne Sprung. */
    private double growth(double factor, double power, int level) {
        int end = config.growthEndLevel();
        double exponential = Math.pow(factor, Math.min(level, end));
        return level <= end ? exponential : exponential * Math.pow((double) level / end, power);
    }
}
