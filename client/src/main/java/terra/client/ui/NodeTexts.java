package terra.client.ui;

import java.util.Locale;

import terra.shared.data.WorldMapConfig;
import terra.shared.world.MapNode;
import terra.shared.world.NodeType;

/** Beschreibt Knoten der Weltkarte überall im Spiel mit denselben Worten. */
final class NodeTexts {
    private NodeTexts() {
    }

    /** Art, Level und Biom in einer Zeile. */
    static String name(Texts texts, WorldMapConfig config, MapNode node) {
        return texts.get("node.name", texts.get("node." + key(node.type())), Integer.toString(node.level()),
                texts.get("biome." + config.biome(node.level())));
    }

    static String key(NodeType type) {
        return type.name().toLowerCase(Locale.ROOT);
    }
}
