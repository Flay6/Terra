package terra.shared.world;

import java.util.Collection;
import java.util.List;
import java.util.NavigableSet;
import java.util.TreeSet;

/**
 * Fortschritt auf der Weltkarte. Gemerkt werden nur die geschafften Knoten, alles andere folgt daraus.
 * Server und Anzeige im Client fragen dieselbe Regel.
 */
public final class MapProgress {
    public enum Status {
        LOCKED,
        OPEN,
        COMPLETED
    }

    private final int freeLevel;
    private final NavigableSet<Integer> completed = new TreeSet<>();

    /** @param freeLevel bis zu diesem Level sind alle Knoten offen, mindestens die Nachbarn der Basis auf Level 1 */
    public MapProgress(int freeLevel) {
        if (freeLevel < 1 || freeLevel > WorldMap.MAX_LEVEL) {
            throw new IllegalArgumentException("Ungültiges Level: " + freeLevel);
        }
        this.freeLevel = freeLevel;
    }

    public int freeLevel() {
        return freeLevel;
    }

    /** Liefert {@code false}, wenn der Knoten schon geschafft war. */
    public boolean complete(int node) {
        return completed.add(node);
    }

    public void completeAll(Collection<Integer> nodes) {
        completed.addAll(nodes);
    }

    /** Nummern aller geschafften Knoten, aufsteigend. */
    public List<Integer> completed() {
        return List.copyOf(completed);
    }

    public Status status(WorldMap map, MapNode node) {
        if (completed.contains(node.id())) {
            return Status.COMPLETED;
        }
        boolean open = node.level() <= freeLevel || node.next().stream().anyMatch(completed::contains)
                || map.nodes(node.level() - 1).stream()
                        .anyMatch(before -> completed.contains(before.id()) && before.next().contains(node.id()));
        return open ? Status.OPEN : Status.LOCKED;
    }

    /** Höchstes Level mit einem offenen oder geschafften Knoten. */
    public int highestOpenLevel() {
        int beyond = completed.isEmpty() ? 0 : MapNode.levelOf(completed.last()) + 1;
        return Math.min(WorldMap.MAX_LEVEL, Math.max(freeLevel, beyond));
    }

    /** Vorschlag für das nächste Ziel: ein offener Knoten so weit draußen wie möglich. */
    public MapNode suggestion(WorldMap map) {
        List<MapNode> furthest = map.nodes(highestOpenLevel());
        return furthest.stream().filter(node -> status(map, node) == Status.OPEN).findFirst()
                .orElse(furthest.getFirst());
    }
}
