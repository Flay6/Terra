package terra.shared.base;

import terra.shared.combat.Balancing;

/**
 * Was in der Basis gerade möglich ist und was nicht. Der Server entscheidet danach, der Client zeigt damit
 * vorher an, woran es liegt.
 */
public final class BaseRules {
    /** Grund, aus dem etwas gerade nicht geht. */
    public enum Obstacle {
        NOT_BUILT,
        MAX_LEVEL,
        GOLD,
        RESOURCES,
        /** Mehr Tränke passen nicht in die Tasche. */
        POTIONS_FULL,
        STORAGE_FULL,
        /** Zu wenig davon im Lager, um es zu verkaufen. */
        STOCK
    }

    private final Balancing balancing;

    public BaseRules(Balancing balancing) {
        this.balancing = balancing;
    }

    /** {@code null}, wenn der nächste Ausbau möglich ist. Gold zahlt, wer den Ausbau auslöst. */
    public Obstacle upgrade(BaseState base, long gold, BuildingType type) {
        int next = base.level(type) + 1;
        if (next > BuildingType.MAX_LEVEL) {
            return Obstacle.MAX_LEVEL;
        }
        if (!base.stock().covers(balancing.upgradeCost(type, next))) {
            return Obstacle.RESOURCES;
        }
        return gold < balancing.upgradeGold(type, next) ? Obstacle.GOLD : null;
    }

    public Obstacle buyPotion(BaseState base, long gold, int potions) {
        int level = base.level(BuildingType.ALCHEMIST);
        if (level == 0) {
            return Obstacle.NOT_BUILT;
        }
        if (potions >= balancing.maxPotions(level)) {
            return Obstacle.POTIONS_FULL;
        }
        return gold < balancing.potionGold() ? Obstacle.GOLD : null;
    }

    /** Gekauft und verkauft wird immer ein ganzes Bündel. */
    public Obstacle buy(BaseState base, long gold, Resource resource) {
        int level = base.level(BuildingType.TRADER);
        if (level == 0) {
            return Obstacle.NOT_BUILT;
        }
        if (base.stock().get(resource) + balancing.tradeAmount() > capacity(base)) {
            return Obstacle.STORAGE_FULL;
        }
        return gold < balancing.buyPrice(resource, level) ? Obstacle.GOLD : null;
    }

    public Obstacle sell(BaseState base, Resource resource) {
        if (base.level(BuildingType.TRADER) == 0) {
            return Obstacle.NOT_BUILT;
        }
        return base.stock().get(resource) < balancing.tradeAmount() ? Obstacle.STOCK : null;
    }

    /** So viel passt von jedem Rohstoff ins Lager. */
    public long capacity(BaseState base) {
        return balancing.capacity(base.level(BuildingType.STORAGE));
    }
}
