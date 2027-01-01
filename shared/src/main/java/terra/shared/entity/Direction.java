package terra.shared.entity;

import terra.shared.core.Angles;

/** Blickrichtung. Die Reihenfolge entspricht den Zeilen im Sprite-Bogen und im Netzwerkformat. */
public enum Direction {
    DOWN,
    LEFT,
    RIGHT,
    UP;

    /** Nächste der vier Richtungen zu einem Winkel. */
    public static Direction of(int angle) {
        return switch ((angle + Angles.STEPS / 8) % Angles.STEPS / (Angles.STEPS / 4)) {
            case 0 -> RIGHT;
            case 1 -> UP;
            case 2 -> LEFT;
            default -> DOWN;
        };
    }
}
