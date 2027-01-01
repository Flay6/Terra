package terra.shared.base;

import java.util.ArrayList;
import java.util.List;

/**
 * Stand der Heimatbasis. Er gehört der Welt, also allen Spielern gemeinsam.
 *
 * @param levels Stufe je Gebäude in der Reihenfolge von {@link BuildingType}, 0 = noch nicht gebaut
 * @param stock  Inhalt des Lagers
 */
public record BaseState(List<Integer> levels, Resources stock) {
    public BaseState {
        levels = List.copyOf(levels);
        if (levels.size() != BuildingType.values().length
                || levels.stream().anyMatch(level -> level < 0 || level > BuildingType.MAX_LEVEL)) {
            throw new IllegalArgumentException("Ungültige Stufen: " + levels);
        }
    }

    public int level(BuildingType type) {
        return levels.get(type.ordinal());
    }

    public BaseState withLevel(BuildingType type, int level) {
        List<Integer> changed = new ArrayList<>(levels);
        changed.set(type.ordinal(), level);
        return new BaseState(changed, stock);
    }

    public BaseState withStock(Resources newStock) {
        return new BaseState(levels, newStock);
    }
}
