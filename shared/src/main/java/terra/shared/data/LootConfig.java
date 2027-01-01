package terra.shared.data;

import java.util.List;

/**
 * Werte aus {@code data/loot.json}, die Formeln dazu stehen in {@link terra.shared.combat.Balancing}.
 * Alle Mengen gelten für Level 1.
 *
 * @param growthPerLevel  Zuwachs aller Mengen je Level, 0,12 = 12 % der Menge von Level 1
 * @param killGold        Gold je besiegtem Gegner für jeden Spieler
 * @param killResources   Rohstoffe je besiegtem Gegner für das gemeinsame Lager
 * @param goalGold        Gold für den geschafften Zielraum
 * @param bossCores       Kerne für einen geschafften Boss-Dungeon
 * @param eliteFactor     Faktor auf Gold und Rohstoffe in Elite-Dungeons
 * @param defeatLoss      verlorener Anteil der gesammelten Rohstoffe bei einer Niederlage
 * @param biomes          Häufigkeit der Rohstoffe je Biom
 */
public record LootConfig(double growthPerLevel, double killGold, double killResources, double chestGold,
                         double chestResources, double goalGold, double goalResources, double bossCores,
                         double eliteFactor, double defeatLoss, List<Biome> biomes) {
    public record Biome(String biome, int wood, int stone, int ore) {
    }

    public LootConfig {
        biomes = biomes == null || biomes.contains(null) ? List.of() : List.copyOf(biomes);
    }

    public Biome biome(String id) {
        return biomes.stream().filter(biome -> id.equals(biome.biome())).findFirst()
                .orElseThrow(() -> new DataException("loot.json: " + id + " fehlt"));
    }

    void validate() {
        range("growthPerLevel", growthPerLevel, 0, 10);
        range("killGold", killGold, 0, 1e6);
        range("killResources", killResources, 0, 1e6);
        range("chestGold", chestGold, 0, 1e6);
        range("chestResources", chestResources, 0, 1e6);
        range("goalGold", goalGold, 0, 1e6);
        range("goalResources", goalResources, 0, 1e6);
        range("bossCores", bossCores, 0, 1e6);
        range("eliteFactor", eliteFactor, 1, 100);
        range("defeatLoss", defeatLoss, 0, 1);
        for (Biome biome : biomes) {
            range(biome.biome() + ".wood", biome.wood(), 0, 1e4);
            range(biome.biome() + ".stone", biome.stone(), 0, 1e4);
            range(biome.biome() + ".ore", biome.ore(), 0, 1e4);
            range(biome.biome() + ": Summe", biome.wood() + biome.stone() + biome.ore(), 1, 1e5);
        }
    }

    private static void range(String name, double value, double min, double max) {
        GameData.requireInRange("loot.json: " + name, (float) value, (float) min, (float) max);
    }
}
