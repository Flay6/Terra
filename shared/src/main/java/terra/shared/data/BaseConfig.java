package terra.shared.data;

import java.util.Arrays;
import java.util.List;

import terra.shared.base.BuildingType;
import terra.shared.base.Resource;

/**
 * Werte aus {@code data/base.json}, die Formeln dazu stehen in {@link terra.shared.combat.Balancing}.
 *
 * @param costGrowth         Faktor auf die Kosten je weiterer Stufe
 * @param coreFromLevel      ab dieser Stufe braucht jeder Ausbau auch Kerne
 * @param coresPerLevel      Kerne auf dieser Stufe, mit jeder weiteren kommen so viele dazu
 * @param attackPerLevel     mehr Schaden je Stufe der Schmiede, 0,04 = 4 %
 * @param healthPerLevel     mehr Leben je Stufe des Trainingsplatzes
 * @param defensePerLevel    zusätzliche Verteidigung je Stufe des Trainingsplatzes
 * @param lootPerLevel       mehr Rohstoffe aus Dungeons je Stufe des Portals nach der ersten
 * @param baseCapacity       Platz je Rohstoff im Lager auf Stufe 1
 * @param potionHeal         Anteil des Lebens, den ein Trank auf Stufe 1 des Alchemisten heilt
 * @param firstPotions       so viele Tränke passen auf Stufe 1 in die Tasche
 * @param levelsPerPotion    nach so vielen Stufen passt einer mehr hinein
 * @param potionPauseSeconds Pause zwischen zwei Tränken
 * @param tradeAmount        so viel kauft oder verkauft ein Handel
 * @param discountPerLevel   Nachlass beim Kaufen je Stufe des Händlers
 * @param sellShare          Anteil des Kaufpreises, den es beim Verkaufen gibt
 * @param sellPerLevel       mehr Erlös je Stufe des Händlers
 */
public record BaseConfig(List<Building> buildings, double costGrowth, int coreFromLevel, int coresPerLevel,
                         double attackPerLevel, double healthPerLevel, double defensePerLevel, double lootPerLevel,
                         int baseCapacity, double capacityGrowth, int potionGold, double potionHeal,
                         double potionHealPerLevel, int firstPotions, int levelsPerPotion, float potionPauseSeconds,
                         int tradeAmount, double woodPrice, double stonePrice, double orePrice,
                         double discountPerLevel, double sellShare, double sellPerLevel) {
    /** Startstufe eines Gebäudes und Kosten seiner ersten Stufe. */
    public record Building(BuildingType type, int startLevel, int gold, int wood, int stone, int ore) {
    }

    public BaseConfig {
        buildings = buildings == null || buildings.contains(null) ? List.of() : List.copyOf(buildings);
    }

    public Building building(BuildingType type) {
        return buildings.get(type.ordinal());
    }

    /** Gold für ein Stück auf Stufe 0 des Händlers. */
    public double price(Resource resource) {
        return switch (resource) {
            case WOOD -> woodPrice;
            case STONE -> stonePrice;
            case ORE -> orePrice;
            case CORE -> throw new IllegalArgumentException("Kerne sind nicht handelbar");
        };
    }

    void validate() {
        if (!buildings.stream().map(Building::type).toList().equals(Arrays.asList(BuildingType.values()))) {
            throw new DataException("base.json: buildings braucht genau " + Arrays.toString(BuildingType.values()));
        }
        for (Building building : buildings) {
            String name = building.type().id();
            range(name + ".startLevel", building.startLevel(), 0, BuildingType.MAX_LEVEL);
            range(name + ".gold", building.gold(), 0, 1e6);
            range(name + ".wood", building.wood(), 0, 1e6);
            range(name + ".stone", building.stone(), 0, 1e6);
            range(name + ".ore", building.ore(), 0, 1e6);
        }
        // Ohne Portal gäbe es keinen Weg zu den Dungeons, ohne Lager keinen Platz für Rohstoffe.
        range("portal.startLevel", building(BuildingType.PORTAL).startLevel(), 1, BuildingType.MAX_LEVEL);
        range("storage.startLevel", building(BuildingType.STORAGE).startLevel(), 1, BuildingType.MAX_LEVEL);
        range("costGrowth", costGrowth, 1, 4);
        range("coreFromLevel", coreFromLevel, 1, BuildingType.MAX_LEVEL + 1);
        range("coresPerLevel", coresPerLevel, 0, 1000);
        range("attackPerLevel", attackPerLevel, 0, 1);
        range("healthPerLevel", healthPerLevel, 0, 1);
        range("defensePerLevel", defensePerLevel, 0, 100);
        range("lootPerLevel", lootPerLevel, 0, 1);
        range("baseCapacity", baseCapacity, 1, 1e6);
        range("capacityGrowth", capacityGrowth, 1, 4);
        range("potionGold", potionGold, 1, 1e6);
        range("potionHeal", potionHeal, 0.01, 1);
        range("potionHealPerLevel", potionHealPerLevel, 0, 1);
        range("firstPotions", firstPotions, 1, 50);
        range("levelsPerPotion", levelsPerPotion, 1, BuildingType.MAX_LEVEL);
        range("potionPauseSeconds", potionPauseSeconds, 0, 60);
        range("tradeAmount", tradeAmount, 1, 1e6);
        range("woodPrice", woodPrice, 0.1, 1e6);
        range("stonePrice", stonePrice, 0.1, 1e6);
        range("orePrice", orePrice, 0.1, 1e6);
        range("discountPerLevel", discountPerLevel, 0, 0.05);
        range("sellShare", sellShare, 0, 1);
        range("sellPerLevel", sellPerLevel, 0, 1);
        int top = BuildingType.MAX_LEVEL;
        if (sellShare * (1 + sellPerLevel * top) >= 1 - discountPerLevel * top) {
            throw new DataException("base.json: Verkaufen darf nie mehr bringen, als Kaufen kostet");
        }
    }

    private static void range(String name, double value, double min, double max) {
        GameData.requireInRange("base.json: " + name, (float) value, (float) min, (float) max);
    }
}
