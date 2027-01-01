package terra.shared.combat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import terra.shared.data.GameData;

class BalancingTest {
    private final Balancing balancing = new Balancing(GameData.load().balancing());

    /** Vorgabe der Projektanweisung: Basis * 1,08^Level bis Level 100. */
    @Test
    void healthFollowsFormulaUpToLevel100() {
        assertEquals(50 * 1.08, balancing.enemyHealth(50, 1, 1), 1e-9);
        assertEquals(50 * Math.pow(1.08, 100), balancing.enemyHealth(50, 100, 1), 1e-6);
    }

    @Test
    void valuesGrowWithoutJumpOrOverflowUpToLevel10000() {
        for (int level = 2; level <= 10_000; level++) {
            double health = balancing.enemyHealth(50, level, 4) / balancing.enemyHealth(50, level - 1, 4);
            double damage = balancing.enemyDamage(10, level) / balancing.enemyDamage(10, level - 1);
            assertTrue(health > 1 && health < 1.081, "Level " + level + ": " + health);
            assertTrue(damage > 1 && damage < health, "Level " + level + ": " + damage);
        }
        // Lebenspunkte und Schadenszahlen werden auch als float übertragen und angezeigt.
        assertTrue(Float.isFinite((float) balancing.enemyHealth(1e6, 10_000, 4)));
    }

    @Test
    void coopAddsHealthAndEnemiesButNoDamage() {
        assertEquals(1.6, balancing.enemyHealth(50, 7, 2) / balancing.enemyHealth(50, 7, 1), 1e-9);
        assertEquals(2.8, balancing.enemyHealth(50, 7, 4) / balancing.enemyHealth(50, 7, 1), 1e-9);
        assertTrue(balancing.campSize(1) < balancing.campSize(2));
        assertTrue(balancing.campSize(2) < balancing.campSize(4));
    }

    @Test
    void defenseReducesButNeverPreventsDamage() {
        assertEquals(90, balancing.damage(100, 0, 1, 0), 1e-9);
        assertEquals(110, balancing.damage(100, 0, 1, 1), 1e-9);
        assertEquals(50, balancing.damage(100, 100, 1, 0.5), 1e-9);
        assertEquals(200, balancing.damage(100, 0, 2, 0.5), 1e-9);
        assertEquals(1, balancing.damage(5, 1e9, 1, 0.5));
    }
}
