package terra.shared.data;

import java.util.List;

import terra.shared.core.SplitMix64;
import terra.shared.world.MapNode;
import terra.shared.world.NodeType;

/**
 * Werte aus {@code data/worldmap.json}.
 *
 * @param biomes            Namen in der Reihenfolge, in der sie aufeinander folgen, danach beginnt es von vorn.
 *                          Zu jedem gehören eine Lichtstimmung in moods.json und ein Text
 * @param levelsPerBiome    so viele Level dauert ein Biom
 * @param minNodes          wenigste Knoten auf einem Level, mindestens 2, damit es immer einen Umweg gibt
 * @param bossNodes         Knoten auf jedem 10. Level
 * @param firstSpecialLevel davor gibt es nur normale Knoten
 * @param normalWeight      Häufigkeit im Verhältnis zu den anderen Gewichten
 */
public record WorldMapConfig(List<String> biomes, int levelsPerBiome, int minNodes, int maxNodes, int bossNodes,
                             int firstSpecialLevel, int normalWeight, int eliteWeight, int treasureWeight,
                             int merchantWeight) {
    private static final int MIN_NODES = 2;

    public WorldMapConfig {
        biomes = biomes == null || biomes.contains(null) ? List.of() : List.copyOf(biomes);
    }

    /** Name des Bioms auf einem Level. */
    public String biome(int level) {
        return biomes.get(biomeIndex(level));
    }

    /** Stelle des Bioms in {@link #biomes}. */
    public int biomeIndex(int level) {
        return (level - 1) / levelsPerBiome % biomes.size();
    }

    public boolean isBossLevel(int level) {
        return DungeonConfig.isBossLevel(level);
    }

    /** Würfelt die Art eines Knotens. Der Zufall rückt dabei immer gleich weit vor. */
    public NodeType type(int level, SplitMix64 random) {
        int roll = random.nextInt(normalWeight + eliteWeight + treasureWeight + merchantWeight);
        if (isBossLevel(level)) {
            return NodeType.BOSS;
        }
        if (level < firstSpecialLevel || roll < normalWeight) {
            return NodeType.NORMAL;
        }
        if (roll < normalWeight + eliteWeight) {
            return NodeType.ELITE;
        }
        return roll < normalWeight + eliteWeight + treasureWeight ? NodeType.TREASURE : NodeType.MERCHANT;
    }

    void validate() {
        if (biomes.isEmpty() || biomes.stream().distinct().count() != biomes.size()) {
            throw new DataException("worldmap.json: biomes braucht mindestens einen Eintrag und keinen doppelt");
        }
        range("levelsPerBiome", levelsPerBiome, 1, 10_000);
        range("minNodes", minNodes, MIN_NODES, MapNode.LANES);
        range("maxNodes", maxNodes, minNodes, MapNode.LANES);
        range("bossNodes", bossNodes, MIN_NODES, MapNode.LANES);
        range("firstSpecialLevel", firstSpecialLevel, 1, 10_000);
        range("normalWeight", normalWeight, 1, 10_000);
        range("eliteWeight", eliteWeight, 0, 10_000);
        range("treasureWeight", treasureWeight, 0, 10_000);
        range("merchantWeight", merchantWeight, 0, 10_000);
    }

    private static void range(String name, int value, int min, int max) {
        GameData.requireInRange("worldmap.json: " + name, value, min, max);
    }
}
