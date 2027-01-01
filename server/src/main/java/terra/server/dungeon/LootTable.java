package terra.server.dungeon;

import terra.shared.base.Resource;
import terra.shared.base.Resources;
import terra.shared.combat.Balancing;
import terra.shared.core.SplitMix64;
import terra.shared.data.GameData;
import terra.shared.data.LootConfig;
import terra.shared.world.NodeType;

/** Würfelt Gold und Rohstoffe für einen Dungeon aus. */
final class LootTable {
    private final LootConfig config;
    private final LootConfig.Biome biome;
    private final SplitMix64 random;
    private final double goldFactor;
    private final double resourceFactor;

    LootTable(GameData data, int level, NodeType type, int portalLevel, SplitMix64 random) {
        Balancing balancing = new Balancing(data);
        this.config = data.loot();
        this.biome = config.biome(data.worldMap().biome(level));
        this.random = random;
        this.goldFactor = balancing.lootFactor(level, type == NodeType.ELITE);
        this.resourceFactor = goldFactor * balancing.portalFactor(portalLevel);
    }

    long killGold() {
        return roll(config.killGold() * goldFactor);
    }

    Resources killResources() {
        return resources(config.killResources());
    }

    long chestGold() {
        return roll(config.chestGold() * goldFactor);
    }

    Resources chestResources() {
        return resources(config.chestResources());
    }

    long goalGold() {
        return roll(config.goalGold() * goldFactor);
    }

    Resources goalResources(boolean boss) {
        Resources found = resources(config.goalResources());
        return boss ? found.with(Resource.CORE, roll(config.bossCores() * goldFactor)) : found;
    }

    private Resources resources(double amount) {
        double share = amount * resourceFactor / (biome.wood() + biome.stone() + biome.ore());
        return new Resources(roll(share * biome.wood()), roll(share * biome.stone()), roll(share * biome.ore()), 0);
    }

    /** Rundet zufällig auf oder ab, sodass der Durchschnitt stimmt. */
    private long roll(double amount) {
        long whole = (long) amount;
        return whole + (random.nextDouble() < amount - whole ? 1 : 0);
    }
}
