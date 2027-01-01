package terra.shared.combat;

import java.util.List;

import terra.shared.base.BaseState;
import terra.shared.base.BuildingType;
import terra.shared.base.Resource;
import terra.shared.base.Resources;
import terra.shared.data.BalancingConfig;
import terra.shared.data.BaseConfig;
import terra.shared.data.GameData;
import terra.shared.data.LootConfig;
import terra.shared.data.PlayerConfig;
import terra.shared.entity.PlayerStats;

/** Alle Formeln für Werte und Schaden. Rechnet mit {@code double}, damit auch Level 10.000 nicht überläuft. */
public final class Balancing {
    /** So viel Verteidigung halbiert den Schaden. */
    private static final double HALVING_DEFENSE = 100;

    private final BalancingConfig config;
    private final BaseConfig base;
    private final LootConfig loot;
    private final PlayerConfig player;

    public Balancing(GameData data) {
        config = data.balancing();
        base = data.base();
        loot = data.loot();
        player = data.player();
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

    /** Basis einer neuen Welt mit leerem Lager. */
    public BaseState newBase() {
        List<Integer> levels = base.buildings().stream().map(BaseConfig.Building::startLevel).toList();
        return new BaseState(levels, Resources.NONE);
    }

    /** Rohstoffe für den Ausbau auf diese Stufe, 1 = Bau. */
    public Resources upgradeCost(BuildingType type, int level) {
        BaseConfig.Building building = base.building(type);
        double factor = costFactor(level);
        long cores = Math.max(0, level - base.coreFromLevel() + 1) * (long) base.coresPerLevel();
        return new Resources(Math.round(building.wood() * factor), Math.round(building.stone() * factor),
                Math.round(building.ore() * factor), cores);
    }

    public long upgradeGold(BuildingType type, int level) {
        return Math.round(base.building(type).gold() * costFactor(level));
    }

    private double costFactor(int level) {
        return Math.pow(base.costGrowth(), level - 1);
    }

    /** Platz je Rohstoff im Lager. */
    public long capacity(int level) {
        return Math.round(base.baseCapacity() * Math.pow(base.capacityGrowth(), level - 1));
    }

    /** Werte aller Figuren einer Welt mit dieser Basis. */
    public PlayerStats playerStats(BaseState state) {
        int training = state.level(BuildingType.TRAINING);
        return new PlayerStats((float) (player.health() * (1 + base.healthPerLevel() * training)),
                (float) (player.attack() * (1 + base.attackPerLevel() * state.level(BuildingType.FORGE))),
                (float) (player.defense() + base.defensePerLevel() * training));
    }

    /** Faktor auf Rohstoffe aus Dungeons. */
    public double portalFactor(int portalLevel) {
        return 1 + base.lootPerLevel() * (portalLevel - 1);
    }

    public long potionGold() {
        return base.potionGold();
    }

    public int maxPotions(int alchemistLevel) {
        return alchemistLevel == 0 ? 0 : base.firstPotions() + (alchemistLevel - 1) / base.levelsPerPotion();
    }

    /** Anteil des vollen Lebens, den ein Trank heilt. */
    public double potionHeal(int alchemistLevel) {
        return Math.min(1, base.potionHeal() + base.potionHealPerLevel() * Math.max(0, alchemistLevel - 1));
    }

    /** So viel von einem Rohstoff wechselt bei einem Handel den Besitzer. */
    public int tradeAmount() {
        return base.tradeAmount();
    }

    /** Gold für ein Bündel beim Händler, nie weniger als der Erlös beim Verkaufen. */
    public long buyPrice(Resource resource, int traderLevel) {
        return Math.max(1, (long) Math.ceil(bundlePrice(resource) * (1 - base.discountPerLevel() * traderLevel)));
    }

    public long sellPrice(Resource resource, int traderLevel) {
        return (long) (bundlePrice(resource) * base.sellShare() * (1 + base.sellPerLevel() * traderLevel));
    }

    private double bundlePrice(Resource resource) {
        return base.price(resource) * base.tradeAmount();
    }

    /** Faktor auf alle Beute in einem Dungeon. Wächst gleichmäßig, damit auch Level 10.000 nicht überläuft. */
    public double lootFactor(int level, boolean elite) {
        return (1 + loot.growthPerLevel() * (level - 1)) * (elite ? loot.eliteFactor() : 1);
    }

    /** Von den gesammelten Rohstoffen geht bei einer Niederlage so viel verloren, im Zweifel abgerundet. */
    public Resources lostOnDefeat(Resources haul) {
        return haul.each(amount -> (long) (amount * loot.defeatLoss()));
    }

    /** Exponentiell bis {@code growthEndLevel}, danach polynomiell und ohne Sprung. */
    private double growth(double factor, double power, int level) {
        int end = config.growthEndLevel();
        double exponential = Math.pow(factor, Math.min(level, end));
        return level <= end ? exponential : exponential * Math.pow((double) level / end, power);
    }
}
