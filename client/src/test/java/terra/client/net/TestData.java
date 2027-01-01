package terra.client.net;

import terra.shared.data.BalancingConfig;
import terra.shared.data.GameData;

/** Spieldaten ohne Gegnerlager, damit nichts die Bewegung stört. */
final class TestData {
    static final GameData PEACEFUL = peaceful();

    private TestData() {
    }

    private static GameData peaceful() {
        GameData data = GameData.load();
        BalancingConfig old = data.balancing();
        return new GameData(data.player(), data.world(), data.weapons(), data.projectiles(), data.enemies(),
                new BalancingConfig(old.healthGrowth(), old.healthPower(), old.damageGrowth(), old.damagePower(),
                        old.growthEndLevel(), old.damageVariance(), old.coopHealth(), old.coopEnemies(), 0,
                        old.campSize(), old.campRespawnSeconds()), data.dungeon(), data.worldMap(), data.base(),
                data.loot());
    }
}
