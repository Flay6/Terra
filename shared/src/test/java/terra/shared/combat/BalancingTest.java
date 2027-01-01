package terra.shared.combat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import terra.shared.base.BaseState;
import terra.shared.base.BuildingType;
import terra.shared.base.Resource;
import terra.shared.base.Resources;
import terra.shared.data.GameData;
import terra.shared.entity.PlayerStats;

class BalancingTest {
    private static final GameData DATA = GameData.load();

    private final Balancing balancing = new Balancing(DATA);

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

    /** Jeder Ausbau muss in das Lager passen, das man zu diesem Zeitpunkt schon haben kann. */
    @Test
    void everyUpgradeFitsIntoTheStorage() {
        for (int level = 2; level <= BuildingType.MAX_LEVEL; level++) {
            Resources room = Resources.NONE.each(amount -> Long.MAX_VALUE).atMost(balancing.capacity(level - 1));
            for (BuildingType type : BuildingType.values()) {
                assertTrue(room.covers(balancing.upgradeCost(type, level)), type + " Stufe " + level);
                assertTrue(balancing.upgradeGold(type, level) > balancing.upgradeGold(type, level - 1));
            }
        }
        assertEquals(0, balancing.upgradeCost(BuildingType.FORGE, 5).core());
        assertTrue(balancing.upgradeCost(BuildingType.FORGE, 6).core() > 0);
    }

    @Test
    void tradingNeverMakesMoney() {
        for (int level = 1; level <= BuildingType.MAX_LEVEL; level++) {
            for (Resource resource : Resource.values()) {
                if (resource.isTradable()) {
                    long sell = balancing.sellPrice(resource, level);
                    assertTrue(sell > 0 && sell < balancing.buyPrice(resource, level), resource + " Stufe " + level);
                }
            }
        }
    }

    @Test
    void buildingsImprovePlayers() {
        BaseState base = balancing.newBase();
        assertEquals(new PlayerStats(DATA.player().health(), DATA.player().attack(), DATA.player().defense()),
                balancing.playerStats(base));
        PlayerStats best = balancing.playerStats(base.withLevel(BuildingType.FORGE, 10)
                .withLevel(BuildingType.TRAINING, 10));
        assertEquals(DATA.player().attack() * 1.4, best.attack(), 1e-3);
        assertEquals(DATA.player().health() * 1.5, best.health(), 1e-3);
        assertEquals(0, balancing.maxPotions(0));
        assertEquals(5, balancing.maxPotions(10));
        assertTrue(balancing.potionHeal(10) > balancing.potionHeal(1) && balancing.potionHeal(10) <= 1);
    }

    @Test
    void lootGrowsAndDefeatCostsHalf() {
        assertEquals(1, balancing.lootFactor(1, false), 1e-9);
        assertTrue(balancing.lootFactor(10_000, true) > balancing.lootFactor(10_000, false));
        assertTrue(balancing.lootFactor(10_000, true) < 1e6);
        assertEquals(new Resources(5, 2, 0, 1), balancing.lostOnDefeat(new Resources(10, 5, 1, 2)));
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
