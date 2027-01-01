package terra.shared.net;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Unterschiede zwischen zwei Ständen von Dingen mit Nummern. */
public record Delta<T>(Map<Integer, T> changed, List<Integer> removed) {
    public Delta {
        changed = Map.copyOf(changed);
        removed = List.copyOf(removed);
    }

    public static <T> Delta<T> between(Map<Integer, T> base, Map<Integer, T> current) {
        Map<Integer, T> changed = new TreeMap<>();
        current.forEach((id, state) -> {
            if (!state.equals(base.get(id))) {
                changed.put(id, state);
            }
        });
        return new Delta<>(changed, base.keySet().stream().filter(id -> !current.containsKey(id)).toList());
    }

    public static <T> Delta<T> none() {
        return new Delta<>(Map.of(), List.of());
    }

    public boolean isEmpty() {
        return changed.isEmpty() && removed.isEmpty();
    }

    /** Stellt den vollständigen Stand wieder her. */
    public Map<Integer, T> applyTo(Map<Integer, T> base) {
        Map<Integer, T> result = new TreeMap<>(base);
        removed.forEach(result::remove);
        result.putAll(changed);
        return result;
    }
}
